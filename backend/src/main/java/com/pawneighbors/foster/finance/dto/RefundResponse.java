package com.pawneighbors.foster.finance.dto;

import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.finance.model.RefundStatus;
import java.time.Instant;
import tools.jackson.databind.JsonNode;

public record RefundResponse(String id, String refundNo, String orderId, String applicantAccountId, String reason,
                             OrderStatus orderStatusBefore, String requestedAmount, JsonNode calculation,
                             String approvedAmount, RefundStatus status, String reviewerId, Instant reviewedAt,
                             String reviewNote, Instant createdAt) {
}
