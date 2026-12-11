package com.pawneighbors.foster.booking.service;

import static com.pawneighbors.foster.booking.service.OrderQueryService.requireOrder;

import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.account.mapper.PetMapper;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.admin.model.PlatformSettingKey;
import com.pawneighbors.foster.admin.service.AdminAuditService;
import com.pawneighbors.foster.booking.model.OrderException;
import com.pawneighbors.foster.admin.service.PlatformSettingService;
import com.pawneighbors.foster.booking.dto.OrderRequests;
import com.pawneighbors.foster.booking.dto.OrderResponses.Summary;
import com.pawneighbors.foster.booking.entity.FosterOrder;
import com.pawneighbors.foster.booking.mapper.OrderMapper;
import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.finance.service.WalletService;
import com.pawneighbors.foster.finance.service.SettlementService;
import com.pawneighbors.foster.institution.mapper.InstitutionMapper;
import com.pawneighbors.foster.institution.mapper.ServicePackageMapper;
import com.pawneighbors.foster.institution.model.InstitutionStatus;
import com.pawneighbors.foster.institution.model.ServiceStatus;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.institution.service.InstitutionSearchService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import tools.jackson.databind.ObjectMapper;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderCommandService {
    private final OrderMapper orders;
    private final AccountMapper accounts;
    private final PetMapper pets;
    private final InstitutionMapper institutions;
    private final ServicePackageMapper packages;
    private final InstitutionAccess access;
    private final InstitutionSearchService publicCatalog;
    private final OrderQuoteService quotes;
    private final OrderCapacityService capacity;
    private final OrderStateService state;
    private final WalletService wallets;
    private final SettlementService settlements;
    private final PlatformSettingService settings;
    private final GeneratedIdMapper ids;
    private final Clock clock;
    private final AdminAuditService audit;
    private final ObjectMapper json;

    public OrderCommandService(OrderMapper orders, AccountMapper accounts, PetMapper pets, InstitutionMapper institutions,
            ServicePackageMapper packages, InstitutionAccess access, InstitutionSearchService publicCatalog,
            OrderQuoteService quotes, OrderCapacityService capacity, OrderStateService state, WalletService wallets,
            PlatformSettingService settings, GeneratedIdMapper ids, Clock clock, AdminAuditService audit, ObjectMapper json,
            SettlementService settlements) {
        this.orders = orders;
        this.accounts = accounts;
        this.pets = pets;
        this.institutions = institutions;
        this.packages = packages;
        this.access = access;
        this.publicCatalog = publicCatalog;
        this.quotes = quotes;
        this.capacity = capacity;
        this.state = state;
        this.wallets = wallets;
        this.settlements = settlements;
        this.settings = settings;
        this.ids = ids;
        this.clock = clock;
        this.audit = audit;
        this.json = json;
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public Summary create(CurrentActor actor, OrderRequests.Create request) {
        actor.requireRole(AccountRole.CUSTOMER);
        var range = request.quote().range();
        // Lock the customer before reading the idempotency key, including when no order exists yet.
        var customer = accounts.lockById(actor.id());
        if (customer == null || customer.getStatus() != AccountStatus.ACTIVE || customer.getRole() != AccountRole.CUSTOMER) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        }
        var existing = orders.findByRequest(actor.id(), request.requestId());
        if (existing != null) {
            if (existing.serviceId() != request.serviceId() || existing.petId() != request.petId()
                    || !existing.checkInDate().equals(range.checkIn()) || !existing.checkOutDate().equals(range.checkOut())
                    || !Objects.equals(orders.previousOrderId(existing.id()), request.previousOrderId())) {
                throw new BusinessException(ErrorCode.REQUEST_CONFLICT);
            }
            return Summary.from(existing);
        }
        if (request.previousOrderId() != null) {
            var previous = requireOrder(orders.lockCustomer(request.previousOrderId(), actor.id()));
            if (previous.serviceId() != request.serviceId() || previous.petId() != request.petId()
                    || !previous.checkOutDate().equals(range.checkIn())
                    || !List.of(OrderStatus.CONFIRMED, OrderStatus.CHECKED_IN, OrderStatus.COMPLETED).contains(previous.status())) {
                throw new BusinessException(ErrorCode.INVALID_RENEWAL);
            }
        }
        var candidate = publicCatalog.requirePublicPackage(request.serviceId());
        var snapshot = publicCatalog.requirePublicInstitution(candidate.institutionId());
        access.lockActiveOwner(snapshot.ownerAccountId());
        var institution = institutions.lockById(snapshot.id());
        var service = packages.lockOwned(institution.id(), request.serviceId());
        if (institution.status() != InstitutionStatus.APPROVED || service == null || service.status() != ServiceStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        var pet = pets.lockOwned(request.petId(), actor.id());
        if (pet == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        quotes.checkEligibility(pet.archivedAt() != null, pet.species(), institution, service, range);
        var quote = quotes.calculate(pet.id(), institution, service, range);
        if (request.quoteRevision() != null && !request.quoteRevision().equals(quote.quoteRevision())) {
            throw new BusinessException(ErrorCode.QUOTE_CHANGED);
        }
        // The customer row is locked before the first consistent read, serializing all their bookings.
        if (orders.hasOverlappingStay(pet.id(), range.checkIn(), range.checkOut())) {
            throw new BusinessException(ErrorCode.PET_STAY_OVERLAP);
        }
        var days = capacity.lockAvailable(service.id(), range);
        orders.insert(new FosterOrder(0, "PF-" + UUID.randomUUID(), actor.id(), institution.id(), service.id(),
                pet.id(), request.requestId(), range.checkIn(), range.checkOut(), institution.timeZone(), 1,
                quote.nights(), service.name(), service.nightlyPrice(), new BigDecimal(quote.totalAmount()),
                quote.cancellationRule().toString(), OrderStatus.PENDING_CONFIRMATION, null, null, null, null, null));
        long orderId = ids.lastInsertId();
        var endOfCheckInDay = range.checkIn().plusDays(1).atStartOfDay(ZoneId.of(institution.timeZone()))
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        var confirmationDeadline = now().plusHours(2);
        orders.setConfirmationDeadline(orderId, confirmationDeadline.isBefore(endOfCheckInDay)
                ? confirmationDeadline : endOfCheckInDay);
        if (request.previousOrderId() != null) {
            orders.linkRenewal(orderId, request.previousOrderId());
        }
        orders.saveCareSnapshot(orderId, json.createObjectNode().put("petName", pet.name())
                .put("vaccinationNotes", pet.vaccinationNotes()).put("specialCareNotes", pet.specialCareNotes()).toString());
        capacity.hold(orderId, days);
        state.created(orderId, institution.ownerAccountId(), actor);
        return Summary.from(orders.find(orderId));
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public Summary accept(CurrentActor actor, long id) {
        var order = lockInstitutionOrder(actor, id);
        if (order.status() == OrderStatus.AWAITING_PAYMENT) {
            return Summary.from(order);
        }
        requireStatus(order, OrderStatus.PENDING_CONFIRMATION);
        var confirmationDeadline = orders.confirmationDeadline(id);
        var now = now();
        if ((confirmationDeadline != null && !now.isBefore(confirmationDeadline))
                || order.checkInDate().isBefore(now.atOffset(ZoneOffset.UTC)
                        .atZoneSameInstant(ZoneId.of(order.stayTimeZone())).toLocalDate())) {
            throw new BusinessException(ErrorCode.CONFIRMATION_EXPIRED);
        }
        var configured = settings.get(PlatformSettingKey.ORDER_PAYMENT_TIMEOUT_MINUTES);
        if (!configured.isIntegralNumber() || !configured.canConvertToInt() || configured.asInt() <= 0) {
            throw new IllegalStateException("Invalid platform payment timeout");
        }
        var deadline = now.plusMinutes(configured.asInt());
        return Summary.from(state.transition(order, OrderStatus.AWAITING_PAYMENT, actor, "ACCEPTED", null,
                deadline, null, null, "机构已接单，请在付款截止前完成支付。"));
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public Summary reject(CurrentActor actor, long id, String reason) {
        var order = lockInstitutionOrder(actor, id);
        if (order.status() == OrderStatus.REJECTED) {
            return Summary.from(order);
        }
        requireStatus(order, OrderStatus.PENDING_CONFIRMATION);
        capacity.release(order);
        return Summary.from(state.transition(order, OrderStatus.REJECTED, actor, "REJECTED", reason,
                null, null, null, "机构已拒绝预约。"));
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public Summary cancel(CurrentActor actor, long id, String reason) {
        var order = lockCustomerOrder(actor, id);
        if (order.status() == OrderStatus.CANCELLED) {
            return Summary.from(order);
        }
        if (order.status() != OrderStatus.PENDING_CONFIRMATION && order.status() != OrderStatus.AWAITING_PAYMENT) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        return Summary.from(cancelOrder(order, actor, "CUSTOMER_CANCELLED", reason, "预约已取消。"));
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public Summary pay(CurrentActor actor, long id) {
        var order = lockCustomerOrder(actor, id);
        if (wallets.findPayment(order.id()) != null) {
            return Summary.from(order);
        }
        if (order.status() == OrderStatus.CANCELLED && order.payDeadlineAt() != null && !now().isBefore(order.payDeadlineAt())) {
            throw new BusinessException(ErrorCode.PAYMENT_EXPIRED);
        }
        requireStatus(order, OrderStatus.AWAITING_PAYMENT);
        if (!now().isBefore(order.payDeadlineAt())) {
            throw new BusinessException(ErrorCode.PAYMENT_EXPIRED);
        }
        access.lockActiveOwner(orders.institutionOwner(order.institutionId()));
        var wallet = wallets.lockForPosting(actor.id());
        var paidAt = now();
        if (!paidAt.isBefore(order.payDeadlineAt())) {
            throw new BusinessException(ErrorCode.PAYMENT_EXPIRED);
        }
        wallets.debitOrder(wallet, order.id(), order.orderNo(), order.totalAmount());
        settlements.snapshot(order.id());
        return Summary.from(state.transition(order, OrderStatus.CONFIRMED, actor, "PAID", null,
                null, paidAt, null, "订单已通过模拟钱包支付。"));
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    @PreAuthorize("@adminPermissionService.canOperate(#actor, 'ORDER_EXCEPTIONS')")
    public Summary cancelException(CurrentActor actor, long id, String reason) {
        actor.requireRole(AccountRole.ADMIN);
        var order = requireOrder(orders.lock(id));
        var now = clock.instant();
        if (order.paidAt() != null || (!OrderException.PAYMENT_OVERDUE.matches(order, now)
                && !OrderException.CHECK_IN_OVERDUE.matches(order, now))) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        var result = cancelOrder(order, actor, "ADMIN_CANCELLED_OVERDUE", reason, "管理员已关闭逾期订单。");
        audit.append(actor, "ORDER_EXCEPTION_CANCELLED", "ORDER", id, reason,
                json.createObjectNode().put("before", order.status().name()).put("after", result.status().name()));
        return Summary.from(result);
    }

    public List<Long> expiredCandidates() {
        return orders.expired(now(), 100);
    }

    public List<Long> expiredConfirmationCandidates() {
        return orders.expiredConfirmations(now());
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public boolean expireConfirmation(long id) {
        var order = orders.lock(id);
        if (order == null || order.status() != OrderStatus.PENDING_CONFIRMATION) {
            return false;
        }
        var deadline = orders.confirmationDeadline(id);
        if (deadline == null || now().isBefore(deadline)) {
            return false;
        }
        cancelOrder(order, null, "CONFIRMATION_TIMEOUT", null, "机构未在期限内确认，预约已取消。");
        return true;
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public boolean expire(long id) {
        var order = orders.lock(id);
        if (order == null || order.status() != OrderStatus.AWAITING_PAYMENT || now().isBefore(order.payDeadlineAt())) {
            return false;
        }
        cancelOrder(order, null, "PAYMENT_TIMEOUT", null, "订单已因支付超时关闭。");
        return true;
    }

    private FosterOrder cancelOrder(FosterOrder order, CurrentActor actor, String code, String reason, String notification) {
        capacity.release(order);
        return state.transition(order, OrderStatus.CANCELLED, actor, code, reason, null, null, null, notification);
    }

    private FosterOrder lockCustomerOrder(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.CUSTOMER);
        return requireOrder(orders.lockCustomer(id, actor.id()));
    }

    private FosterOrder lockInstitutionOrder(CurrentActor actor, long id) {
        var candidate = access.memberInstitution(actor);
        var order = requireOrder(orders.lockInstitution(id, candidate.id()));
        var institution = access.lockMemberForWork(actor);
        if (institution.status() != InstitutionStatus.APPROVED) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        return order;
    }

    private void requireStatus(FosterOrder order, OrderStatus expected) {
        if (order.status() != expected) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }
}
