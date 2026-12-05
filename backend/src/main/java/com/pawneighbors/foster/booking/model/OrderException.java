package com.pawneighbors.foster.booking.model;

import com.pawneighbors.foster.booking.entity.FosterOrder;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

public enum OrderException {
    PAYMENT_OVERDUE, CHECK_IN_OVERDUE, CHECK_OUT_OVERDUE;

    public boolean matches(FosterOrder order, Instant now) {
        var today = now.atZone(ZoneId.of(order.stayTimeZone())).toLocalDate();
        return switch (this) {
            case PAYMENT_OVERDUE -> order.status() == OrderStatus.AWAITING_PAYMENT
                    && !order.payDeadlineAt().isAfter(LocalDateTime.ofInstant(now, ZoneOffset.UTC));
            case CHECK_IN_OVERDUE -> (order.status() == OrderStatus.PENDING_CONFIRMATION
                    || order.status() == OrderStatus.AWAITING_PAYMENT || order.status() == OrderStatus.CONFIRMED)
                    && order.checkedInAt() == null && order.checkInDate().isBefore(today);
            case CHECK_OUT_OVERDUE -> order.status() == OrderStatus.CHECKED_IN
                    && order.checkedOutAt() == null && order.checkOutDate().isBefore(today);
        };
    }
}
