package com.pawneighbors.foster.booking.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.mapper.PetMapper;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.booking.dto.OrderResponses;
import com.pawneighbors.foster.booking.entity.FosterOrder;
import com.pawneighbors.foster.booking.mapper.OrderMapper;
import com.pawneighbors.foster.booking.mapper.AdminOrderQueryMapper;
import com.pawneighbors.foster.booking.mapper.OrderStatusHistoryMapper;
import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.booking.model.OrderException;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional(readOnly = true)
public class OrderQueryService {
    private final OrderMapper orders;
    private final AdminOrderQueryMapper adminOrders;
    private final Clock clock;
    private final PetMapper pets;
    private final OrderStatusHistoryMapper history;
    private final InstitutionAccess institutions;
    private final ObjectMapper json;

    public OrderQueryService(OrderMapper orders, PetMapper pets, OrderStatusHistoryMapper history,
                             InstitutionAccess institutions, ObjectMapper json, AdminOrderQueryMapper adminOrders, Clock clock) {
        this.orders = orders;
        this.adminOrders = adminOrders;
        this.clock = clock;
        this.pets = pets;
        this.history = history;
        this.institutions = institutions;
        this.json = json;
    }

    public PageResult<OrderResponses.Summary> customerList(CurrentActor actor, long page, long size, OrderStatus status,
            String group, String keyword) {
        actor.requireRole(AccountRole.CUSTOMER);
        return summaries(orders.listCustomer(new Page<>(page, size), actor.id(), status, group,
                keyword == null ? null : keyword.strip()), true);
    }

    public PageResult<OrderResponses.Summary> institutionList(CurrentActor actor, long page, long size, OrderStatus status,
            String keyword, java.time.LocalDate from, java.time.LocalDate to, String sort) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        return summaries(orders.listInstitution(new Page<>(page, size), institutions.memberInstitution(actor).id(), status,
                keyword, from, to, sort));
    }

    public OrderResponses.Detail adminDetail(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.ADMIN);
        return detail(requireOrder(orders.find(id)));
    }

    public PageResult<OrderResponses.Summary> adminList(CurrentActor actor, String number, Long institution,
            OrderStatus status, OrderException exception, long page, long size) {
        actor.requireRole(AccountRole.ADMIN);
        var now = clock.instant();
        var zones = exception == null || exception == OrderException.PAYMENT_OVERDUE
                ? List.<AdminOrderQueryMapper.ZoneDate>of()
                : adminOrders.zoneDates(now);
        return summaries(adminOrders.list(new Page<>(page, size), number, institution, status, exception,
                LocalDateTime.ofInstant(now, ZoneOffset.UTC), zones));
    }

    public OrderResponses.Detail customerDetail(CurrentActor actor, long id) {
        return detail(customerOrder(actor, id));
    }

    public OrderResponses.Detail institutionDetail(CurrentActor actor, long id) {
        return detail(institutionOrder(actor, id));
    }

    public enum AssistantOrderMatch { FOUND, NOT_FOUND, CHOOSE }

    public record AssistantOrder(AssistantOrderMatch match, FosterOrder order) {
    }

    @Transactional(readOnly = true)
    public AssistantOrder assistantOrder(CurrentActor actor, Long id, List<String> numbers) {
        actor.requireRole(AccountRole.CUSTOMER);
        if (id == null && numbers.isEmpty()) {
            var candidates = orders.findCustomerAssistantCandidates(actor.id());
            return switch (candidates.size()) {
                case 0 -> new AssistantOrder(AssistantOrderMatch.NOT_FOUND, null);
                case 1 -> new AssistantOrder(AssistantOrderMatch.FOUND, candidates.getFirst());
                default -> new AssistantOrder(AssistantOrderMatch.CHOOSE, null);
            };
        }
        var byId = id == null ? null : orders.findCustomer(id, actor.id());
        var byNumbers = numbers.isEmpty() ? List.<FosterOrder>of() : orders.findCustomerByNumbers(actor.id(), numbers);
        if ((id != null && byId == null) || byNumbers.size() != numbers.size()) {
            return new AssistantOrder(AssistantOrderMatch.NOT_FOUND, null);
        }
        if (byNumbers.size() > 1) {
            return new AssistantOrder(AssistantOrderMatch.CHOOSE, null);
        }
        var byNumber = byNumbers.isEmpty() ? null : byNumbers.getFirst();
        if (byId != null && byNumber != null && byId.id() != byNumber.id()) {
            return new AssistantOrder(AssistantOrderMatch.CHOOSE, null);
        }
        return new AssistantOrder(AssistantOrderMatch.FOUND, byId == null ? byNumber : byId);
    }

    public FosterOrder customerOrder(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.CUSTOMER);
        return requireOrder(orders.findCustomer(id, actor.id()));
    }

    public FosterOrder institutionOrder(CurrentActor actor, long id) {
        return requireOrder(orders.findInstitution(id, institutions.memberInstitution(actor).id()));
    }

    public static FosterOrder requireOrder(FosterOrder order) {
        if (order == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return order;
    }

    private OrderResponses.Detail detail(FosterOrder order) {
        var pet = pets.findOwned(order.petId(), order.customerAccountId());
        var names = namesByOrder(List.of(order)).get(order.id());
        var summary = OrderResponses.Summary.from(order,
                names == null ? null : names.petName(),
                names == null ? null : names.institutionName(),
                names == null ? null : names.customerName(),
                names == null ? null : names.confirmationDeadlineAt(),
                names == null ? null : names.previousOrderId(), null);
        String snapshot = orders.careSnapshot(order.id());
        return new OrderResponses.Detail(summary, pet.toResponse(), json.readTree(order.cancellationRuleSnapshot()),
                history.list(order.id()).stream().map(OrderResponses.TimelineEntry::from).toList(),
                snapshot == null ? null : json.readTree(snapshot));
    }

    private PageResult<OrderResponses.Summary> summaries(IPage<FosterOrder> page) {
        return summaries(page, false);
    }

    private PageResult<OrderResponses.Summary> summaries(IPage<FosterOrder> page, boolean includePhoto) {
        var records = page.getRecords();
        var names = namesByOrder(records);
        return new PageResult<>(records.stream().map(order -> {
                    var orderNames = names.get(order.id());
                    return OrderResponses.Summary.from(order,
                            orderNames == null ? null : orderNames.petName(),
                            orderNames == null ? null : orderNames.institutionName(),
                            orderNames == null ? null : orderNames.customerName(),
                            orderNames == null ? null : orderNames.confirmationDeadlineAt(),
                            orderNames == null ? null : orderNames.previousOrderId(),
                            includePhoto && orderNames != null ? orderNames.petPhotoFileId() : null);
                }).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    private Map<Long, OrderMapper.OrderNames> namesByOrder(List<FosterOrder> records) {
        if (records.isEmpty()) return Map.of();
        var ids = records.stream().map(FosterOrder::id).toList();
        return orders.names(ids).stream().collect(Collectors.toMap(OrderMapper.OrderNames::orderId, Function.identity()));
    }
}
