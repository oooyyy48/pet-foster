package com.pawneighbors.foster.booking.service;

import org.springframework.security.access.prepost.PreAuthorize;
import static com.pawneighbors.foster.booking.service.OrderQueryService.requireOrder;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.service.AdminAuditService;
import com.pawneighbors.foster.booking.entity.FosterOrder;
import com.pawneighbors.foster.booking.mapper.OrderMapper;
import com.pawneighbors.foster.booking.model.CancellationRule;
import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.booking.model.OrderException;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.finance.dto.RefundRequests;
import com.pawneighbors.foster.finance.dto.RefundResponse;
import com.pawneighbors.foster.finance.entity.RefundRequestEntity;
import com.pawneighbors.foster.finance.model.Money;
import com.pawneighbors.foster.finance.model.RefundStatus;
import com.pawneighbors.foster.finance.service.RefundRequestService;
import com.pawneighbors.foster.finance.service.WalletService;
import com.pawneighbors.foster.finance.service.SettlementService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class OrderRefundService {
    private final OrderMapper orders;
    private final RefundRequestService refunds;
    private final OrderCapacityService capacity;
    private final WalletService wallets;
    private final OrderStateService state;
    private final AdminAuditService audit;
    private final ObjectMapper json;
    private final Clock clock;
    private final SettlementService settlements;

    public OrderRefundService(OrderMapper orders, RefundRequestService refunds, OrderCapacityService capacity,
            WalletService wallets, OrderStateService state, AdminAuditService audit, ObjectMapper json, Clock clock,
            SettlementService settlements) {
        this.orders = orders;
        this.refunds = refunds;
        this.capacity = capacity;
        this.wallets = wallets;
        this.state = state;
        this.audit = audit;
        this.json = json;
        this.clock = clock;
        this.settlements = settlements;
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public RefundResponse apply(CurrentActor actor, long orderId, RefundRequests.Apply request) {
        actor.requireRole(AccountRole.CUSTOMER);
        return applyToOrder(actor, requireOrder(orders.lockCustomer(orderId, actor.id())), request, false);
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    @PreAuthorize("@adminPermissionService.canOperate(#actor, 'ORDER_EXCEPTIONS')")
    public RefundResponse applyForNoShow(CurrentActor actor, long orderId, String requestId, String reason) {
        actor.requireRole(AccountRole.ADMIN);
        return applyToOrder(actor, requireOrder(orders.lock(orderId)), new RefundRequests.Apply(requestId, reason, null), true);
    }

    private RefundResponse applyToOrder(CurrentActor actor, FosterOrder order, RefundRequests.Apply request, boolean noShow) {
        long orderId = order.id();
        var previous = refunds.findByRequest(orderId, request.requestId());
        var requested = request.requestedAmount() == null ? null : Money.positive(request.requestedAmount());
        if (previous != null) {
            var snapshot = json.readTree(previous.calculationSnapshot());
            boolean supplied = snapshot.path("amountSpecified").asBoolean(true);
            if (snapshot.path("adminInitiated").asBoolean(false) != noShow
                    || !previous.reason().equals(request.reason()) || supplied != (requested != null)
                    || (requested != null && previous.requestedAmount().compareTo(requested) != 0)) {
                throw new BusinessException(ErrorCode.REQUEST_CONFLICT);
            }
            return refunds.response(previous);
        }
        if (order.status() != OrderStatus.CONFIRMED && order.status() != OrderStatus.CHECKED_IN) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        if (noShow && !OrderException.CHECK_IN_OVERDUE.matches(order, clock.instant())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        var payment = wallets.findPayment(orderId);
        if (payment == null) {
            throw new IllegalStateException("Paid order is missing its wallet ledger entry");
        }
        var rule = json.readTree(order.cancellationRuleSnapshot());
        var maximum = CancellationRule.from(rule).maximum(payment.amount(), order.checkedInAt() != null);
        if (maximum.signum() <= 0) {
            throw new BusinessException(ErrorCode.REFUND_NOT_AVAILABLE);
        }
        if (requested != null && requested.compareTo(maximum) > 0) {
            throw new BusinessException(ErrorCode.AMOUNT_OUT_OF_RANGE);
        }
        var snapshot = json.createObjectNode().put("paidAmount", payment.amount().toPlainString())
                .put("maximumAmount", maximum.toPlainString()).put("amountSpecified", requested != null);
        if (noShow) {
            snapshot.put("adminInitiated", true);
        }
        snapshot.set("rule", rule);
        var saved = refunds.create(new RefundRequestEntity(0, "RF-" + UUID.randomUUID(), orderId, order.customerAccountId(),
                request.requestId(), request.reason(), order.status(), requested == null ? maximum : requested,
                snapshot.toString(), null, RefundStatus.PENDING, null, null, null, null));
        state.transition(order, OrderStatus.REFUND_PENDING, actor,
                noShow ? "ADMIN_REFUND_REQUESTED_OVERDUE" : "REFUND_REQUESTED", request.reason(),
                null, null, null, noShow ? "管理员已为逾期未入住订单发起退款审核。" : null);
        if (noShow) {
            audit.append(actor, "ORDER_EXCEPTION_REFUND_REQUESTED", "ORDER", orderId, request.reason(),
                    json.createObjectNode().put("refundId", saved.id()));
        }
        return refunds.response(saved);
    }

    @Transactional(readOnly = true)
    public List<RefundResponse> listOrder(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.CUSTOMER);
        requireOrder(orders.findCustomer(id, actor.id()));
        return refunds.listOrder(id);
    }

    public PageResult<RefundResponse> queue(CurrentActor actor, RefundStatus status, long page, long size) {
        actor.requireRole(AccountRole.ADMIN);
        return refunds.queue(status, page, size);
    }

    public RefundResponse detail(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.ADMIN);
        return refunds.response(refunds.find(id));
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    @PreAuthorize("@adminPermissionService.canOperate(#actor, 'REFUND_REVIEW')")
    public RefundResponse decide(CurrentActor actor, long id, RefundRequests.Decision request) {
        actor.requireRole(AccountRole.ADMIN);
        var order = requireOrder(orders.lock(refunds.find(id).orderId()));
        var refund = refunds.lock(id);
        var status = RefundStatus.valueOf(request.decision().name());
        boolean approved = status == RefundStatus.APPROVED;
        var amount = approved && request.approvedAmount() != null ? Money.positive(request.approvedAmount()) : null;
        var checkedOut = request.actualCheckoutAt() == null ? null
                : LocalDateTime.ofInstant(request.actualCheckoutAt().truncatedTo(ChronoUnit.MILLIS), ZoneOffset.UTC);
        if ((approved && amount == null) || (!approved && (request.approvedAmount() != null || checkedOut != null))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        if (refund.status() != RefundStatus.PENDING) {
            if (refund.status() != status || !refund.reviewNote().equals(request.note())
                    || (approved && (refund.approvedAmount().compareTo(amount) != 0 || !Objects.equals(order.checkedOutAt(), checkedOut)))) {
                throw new BusinessException(ErrorCode.REQUEST_CONFLICT);
            }
            return refunds.response(refund);
        }
        if (order.status() != OrderStatus.REFUND_PENDING) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        if (approved) {
            var calculation = json.readTree(refund.calculationSnapshot());
            var payment = wallets.findPayment(order.id());
            if (payment == null || amount.compareTo(refund.requestedAmount()) > 0 || amount.compareTo(payment.amount()) > 0
                    || amount.compareTo(new BigDecimal(calculation.path("maximumAmount").asString())) > 0) {
                throw new BusinessException(ErrorCode.AMOUNT_OUT_OF_RANGE);
            }
            settleApprovedCapacity(order, checkedOut);
            wallets.creditRefund(order.customerAccountId(), order.id(), refund.id(), refund.refundNo(), amount);
            settlements.settle(order, amount);
        }
        var result = refunds.decide(id, status, actor.id(), request.note(), amount);
        state.transition(order, approved ? OrderStatus.REFUNDED : refund.orderStatusBefore(), actor,
                approved ? "REFUND_APPROVED" : "REFUND_REJECTED", request.note(), null, null, checkedOut,
                approved ? "模拟钱包退款已入账。" : "退款申请未获批准，请查看审核意见。");
        var change = json.createObjectNode().put("orderId", order.id()).put("status", status.name());
        if (approved) {
            change.put("approvedAmount", amount.toPlainString());
        }
        audit.append(actor, "REFUND_DECIDED", "REFUND_REQUEST", refund.id(), request.note(), change);
        return refunds.response(result);
    }

    private void settleApprovedCapacity(FosterOrder order, LocalDateTime checkedOut) {
        if (order.checkedInAt() == null) {
            if (checkedOut != null) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST);
            }
            capacity.release(order);
            return;
        }
        if (checkedOut == null || checkedOut.isBefore(order.checkedInAt()) || checkedOut.toInstant(ZoneOffset.UTC).isAfter(clock.instant())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        capacity.settleStay(order, checkedOut);
    }
}
