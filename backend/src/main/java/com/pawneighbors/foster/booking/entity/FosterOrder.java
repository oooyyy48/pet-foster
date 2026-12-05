package com.pawneighbors.foster.booking.entity;

import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.common.model.StayRange;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record FosterOrder(long id, String orderNo, long customerAccountId, long institutionId, long serviceId,
                          long petId, String createRequestId, LocalDate checkInDate, LocalDate checkOutDate,
                          String stayTimeZone, int petCount, int nights, String serviceNameSnapshot,
                          BigDecimal nightlyPriceSnapshot, BigDecimal totalAmount, String cancellationRuleSnapshot,
                          OrderStatus status, LocalDateTime payDeadlineAt, LocalDateTime paidAt,
                          LocalDateTime checkedInAt, LocalDateTime checkedOutAt, LocalDateTime createdAt) {
    public StayRange range() {
        return new StayRange(checkInDate, checkOutDate);
    }
}
