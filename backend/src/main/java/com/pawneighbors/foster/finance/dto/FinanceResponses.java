package com.pawneighbors.foster.finance.dto;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

public final class FinanceResponses {
    private FinanceResponses() {
    }

    public static String id(Long value) {
        return value == null ? null : value.toString();
    }

    public static Instant time(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    public record Balance(String availableBalance, String frozenBalance, String currency, String timeZone) {
    }

    public record Institution(String id, String name) {
    }

    public record Entry(String id, String businessType, String direction, String amount, String balanceAfter,
                        String frozenAfter, String institutionId, String institutionName, String orderId, String orderNo,
                        String status, Instant createdAt, String withdrawalId, String paidAmount, String refundedAmount,
                        String commissionAmount, String institutionAmount, Integer ruleVersion, String reviewNote) {
    }

    public record Withdrawal(String id, String institutionId, String institutionName, String amount, String status,
                             Instant createdAt, Instant reviewedAt, String reviewNote) {
    }

    public record Revenue(String commissionAmount, String institutionAmount, long settlements, String timeZone) {
    }
}
