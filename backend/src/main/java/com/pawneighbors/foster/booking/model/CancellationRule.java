package com.pawneighbors.foster.booking.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import tools.jackson.databind.JsonNode;

public record CancellationRule(int version, BigDecimal beforeCheckInRatio, BigDecimal afterCheckInRatio,
                               RoundingMode roundingMode) {
    public static CancellationRule from(JsonNode json) {
        if (!json.path("version").isIntegralNumber() || json.path("version").asInt() < 1) {
            throw new IllegalStateException("Invalid cancellation rule version");
        }
        return new CancellationRule(json.path("version").asInt(), ratio(json.path("beforeCheckInRatio")),
                ratio(json.path("afterCheckInRatio")), RoundingMode.valueOf(json.path("roundingMode").asString()));
    }

    public BigDecimal maximum(BigDecimal paidAmount, boolean checkedIn) {
        var ratio = checkedIn ? afterCheckInRatio : beforeCheckInRatio;
        return paidAmount.multiply(ratio).setScale(2, roundingMode);
    }

    private static BigDecimal ratio(JsonNode node) {
        if (!node.isNumber() || node.decimalValue().signum() < 0 || node.decimalValue().compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalStateException("Invalid cancellation rule ratio");
        }
        return node.decimalValue();
    }
}
