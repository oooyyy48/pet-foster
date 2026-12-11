package com.pawneighbors.foster.booking.service;

import org.springframework.security.access.prepost.PreAuthorize;
import static com.pawneighbors.foster.booking.service.OrderQueryService.requireOrder;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.service.AdminAuditService;
import com.pawneighbors.foster.booking.dto.OrderResponses.Summary;
import com.pawneighbors.foster.booking.entity.FosterOrder;
import com.pawneighbors.foster.booking.model.OrderException;
import com.pawneighbors.foster.booking.mapper.OrderMapper;
import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.finance.service.SettlementService;
import java.math.BigDecimal;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class OrderFulfillmentService {
    private final InstitutionAccess institutions;
    private final OrderMapper orders;
    private final OrderCapacityService capacity;
    private final OrderStateService state;
    private final Clock clock;
    private final AdminAuditService audit;
    private final ObjectMapper json;
    private final SettlementService settlements;

    public OrderFulfillmentService(InstitutionAccess institutions, OrderMapper orders, OrderCapacityService capacity,
                                   OrderStateService state, Clock clock, AdminAuditService audit, ObjectMapper json,
                                   SettlementService settlements) {
        this.institutions = institutions;
        this.orders = orders;
        this.capacity = capacity;
        this.state = state;
        this.clock = clock;
        this.audit = audit;
        this.json = json;
        this.settlements = settlements;
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public Summary checkIn(CurrentActor actor, long id) {
        var order = requireOrder(orders.lockInstitution(id, institutions.memberInstitution(actor).id()));
        if (actor.isStaff()) institutions.lockMemberForWork(actor);
        if (order.status() == OrderStatus.CHECKED_IN) {
            return Summary.from(order);
        }
        var now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        if (order.status() != OrderStatus.CONFIRMED
                || !now.atZone(ZoneId.of(order.stayTimeZone())).toLocalDate().equals(order.checkInDate())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        return Summary.from(state.transition(order, OrderStatus.CHECKED_IN, actor, "CHECKED_IN", null, null, null,
                LocalDateTime.ofInstant(now, ZoneOffset.UTC), null, "宠物已登记入住。"));
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public Summary checkOut(CurrentActor actor, long id) {
        var order = requireOrder(orders.lockInstitution(id, institutions.memberInstitution(actor).id()));
        if (actor.isStaff()) institutions.lockMemberForWork(actor);
        if (order.status() == OrderStatus.COMPLETED) {
            return Summary.from(order);
        }
        if (order.status() != OrderStatus.CHECKED_IN) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        return complete(actor, order, "CHECKED_OUT", null, clock.instant());
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    @PreAuthorize("@adminPermissionService.canOperate(#actor, 'ORDER_EXCEPTIONS')")
    public Summary completeOverdue(CurrentActor actor, long id, String reason, Instant actualCheckoutAt) {
        actor.requireRole(AccountRole.ADMIN);
        var order = requireOrder(orders.lock(id));
        var now = clock.instant();
        if (!OrderException.CHECK_OUT_OVERDUE.matches(order, now)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        if (actualCheckoutAt != null && actualCheckoutAt.isAfter(now)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var result = complete(actor, order, "ADMIN_CHECKED_OUT_OVERDUE", reason,
                actualCheckoutAt == null ? now : actualCheckoutAt);
        audit.append(actor, "ORDER_EXCEPTION_CHECKED_OUT", "ORDER", id, reason,
                json.createObjectNode().put("before", order.status().name()).put("after", result.status().name())
                        .put("checkedOutAt", result.checkedOutAt().toString()));
        return result;
    }

    @PreAuthorize("@adminPermissionService.canOperate(#actor, 'ORDER_EXCEPTIONS')")
    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public Summary registerLateArrival(CurrentActor actor, long id, String reason) {
        var order = requireOrder(orders.lock(id));
        var now = clock.instant();
        var today = now.atZone(ZoneId.of(order.stayTimeZone())).toLocalDate();
        if (order.status() != OrderStatus.CONFIRMED || !today.isAfter(order.checkInDate())
                || !today.isBefore(order.checkOutDate())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        var actual = LocalDateTime.ofInstant(now.truncatedTo(ChronoUnit.MILLIS), ZoneOffset.UTC);
        var saved = state.transition(order, OrderStatus.CHECKED_IN, actor, "ADMIN_LATE_CHECK_IN", reason,
                null, null, actual, null, "平台已补办迟到入住，请查看寄养详情。");
        audit.append(actor, "ORDER_EXCEPTION_CHECKED_IN", "ORDER", id, reason,
                json.createObjectNode().put("before", order.status().name()).put("after", saved.status().name()));
        return Summary.from(saved);
    }

    private Summary complete(CurrentActor actor, FosterOrder order, String code, String reason, Instant actualCheckoutAt) {
        var checkedOut = LocalDateTime.ofInstant(actualCheckoutAt.truncatedTo(ChronoUnit.MILLIS), ZoneOffset.UTC);
        if (checkedOut.isBefore(order.checkedInAt())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        capacity.settleStay(order, checkedOut);
        settlements.settle(order, BigDecimal.ZERO);
        return Summary.from(state.transition(order, OrderStatus.COMPLETED, actor, code, reason, null, null,
                checkedOut, "宠物已登记离店。"));
    }
}
