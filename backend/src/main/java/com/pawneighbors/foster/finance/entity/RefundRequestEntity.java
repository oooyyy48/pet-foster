package com.pawneighbors.foster.finance.entity;

import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.finance.model.RefundStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RefundRequestEntity(long id, String refundNo, long orderId, long applicantAccountId, String requestId,
                                  String reason, OrderStatus orderStatusBefore, BigDecimal requestedAmount,
                                  String calculationSnapshot, BigDecimal approvedAmount, RefundStatus status,
                                  Long reviewerId, LocalDateTime reviewedAt, String reviewNote, LocalDateTime createdAt) {
}
