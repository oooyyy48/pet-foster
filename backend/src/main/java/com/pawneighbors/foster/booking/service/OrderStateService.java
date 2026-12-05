package com.pawneighbors.foster.booking.service;

import com.pawneighbors.foster.booking.entity.FosterOrder;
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

    public OrderStateService(OrderMapper orders, OrderStatusHistoryMapper history, GeneratedIdMapper ids,
                             NotificationOutboxService outbox) {
        this.orders = orders;
        this.history = history;
        this.ids = ids;
        this.outbox = outbox;
    }

    public void created(long orderId, CurrentActor actor) {
        history.insert(orderId, null, OrderStatus.PENDING_CONFIRMATION, actor.role().name(), actor.id(), "CREATED", null);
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
        if (notification != null) {
            outbox.orderChanged(ids.lastInsertId(), order.customerAccountId(), order.id(), "订单状态更新", notification);
        }
        return orders.find(order.id());
    }
}
