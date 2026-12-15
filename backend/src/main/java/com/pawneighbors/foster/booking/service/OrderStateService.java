package com.pawneighbors.foster.booking.service;

import com.pawneighbors.foster.booking.entity.FosterOrder;
import com.pawneighbors.foster.chat.ChatDirectory;
import com.pawneighbors.foster.booking.mapper.OrderMapper;
import com.pawneighbors.foster.booking.mapper.OrderStatusHistoryMapper;
import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.notification.service.NotificationOutboxService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class OrderStateService {
    private final OrderMapper orders;
    private final OrderStatusHistoryMapper history;
    private final GeneratedIdMapper ids;
    private final NotificationOutboxService outbox;
    private final ChatDirectory chats;

    public OrderStateService(OrderMapper orders, OrderStatusHistoryMapper history, GeneratedIdMapper ids,
                             NotificationOutboxService outbox, ChatDirectory chats) {
        this.chats = chats;
        this.orders = orders;
        this.history = history;
        this.ids = ids;
        this.outbox = outbox;
    }

    public void created(long orderId, long institutionOwnerId, CurrentActor actor) {
        history.insert(orderId, null, OrderStatus.PENDING_CONFIRMATION, actor.role().name(), actor.id(), "CREATED", null);
        long historyId=ids.lastInsertId();
        outbox.orderChanged(historyId, institutionOwnerId, orderId, "新寄养预约", "有新的寄养预约等待确认。");
        outbox.fulfillment(historyId,orderId,"新寄养预约","有新的寄养预约等待确认。");
        chats.attachOrder(orderId);
    }

    public FosterOrder transition(FosterOrder order, OrderStatus next, CurrentActor actor, String reasonCode,
                                  String reason, LocalDateTime deadline, LocalDateTime paidAt,
                                  LocalDateTime checkedOut, String notification) {
        return transition(order, next, actor, reasonCode, reason, deadline, paidAt, null, checkedOut, notification);
    }

    public FosterOrder transition(FosterOrder order, OrderStatus next, CurrentActor actor, String reasonCode,
                                  String reason, LocalDateTime deadline, LocalDateTime paidAt, LocalDateTime checkedIn,
                                  LocalDateTime checkedOut, String notification) {
        if (orders.transition(order.id(), order.status(), next, deadline, paidAt, checkedIn, checkedOut) != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        history.insert(order.id(), order.status(), next, actor == null ? "SYSTEM" : actor.role().name(),
                actor == null ? null : actor.id(), reasonCode, reason);
        long eventId = ids.lastInsertId();
        if (notification != null) {
            outbox.orderChanged(eventId, order.customerAccountId(), order.id(), "订单状态更新", notification);
        }
        var institutionNotice = switch (reasonCode) {
            case "PAID" -> "用户已完成支付，请准备寄养。";
            case "CUSTOMER_CANCELLED", "PAYMENT_TIMEOUT", "CONFIRMATION_TIMEOUT", "ADMIN_CANCELLED_OVERDUE" -> "预约已取消，请查看预约详情。";
            case "REFUND_REQUESTED", "ADMIN_REFUND_REQUESTED_OVERDUE" -> "预约进入退款审核，请关注处理进度。";
            case "REFUND_APPROVED", "REFUND_REJECTED" -> "退款审核已结束，请查看预约详情。";
            case "ADMIN_LATE_CHECK_IN", "ADMIN_CHECKED_OUT_OVERDUE" -> "平台已补办寄养登记，请查看预约详情。";
            default -> null;
        };
        if (institutionNotice != null) {
            long recipient = orders.institutionOwner(order.institutionId());
            outbox.orderChanged(eventId, recipient, order.id(), "寄养预约更新", institutionNotice);
            if (!reasonCode.contains("REFUND")) outbox.fulfillment(eventId,order.id(),"寄养预约更新",institutionNotice);
        }
        chats.orderChanged(order.id());
        return orders.find(order.id());
    }
}
