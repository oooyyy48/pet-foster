package com.pawneighbors.foster.booking.entity;

import com.pawneighbors.foster.booking.model.OrderStatus;
import java.time.LocalDateTime;

public record OrderHistory(OrderStatus fromStatus, OrderStatus toStatus, String actorType, Long actorAccountId,
                           String reasonCode, String reasonText, LocalDateTime createdAt) {
}
