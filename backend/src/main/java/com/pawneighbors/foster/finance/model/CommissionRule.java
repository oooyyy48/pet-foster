package com.pawneighbors.foster.finance.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record CommissionRule(int version, BigDecimal firstRate, BigDecimal secondRate, BigDecimal thirdRate) {
    private static final BigDecimal FIRST_LIMIT = new BigDecimal("300.00");
    private static final BigDecimal SECOND_LIMIT = new BigDecimal("1000.00");

    public BigDecimal commission(BigDecimal net) {
        var first = net.min(FIRST_LIMIT);
        var second = net.min(SECOND_LIMIT).subtract(FIRST_LIMIT).max(BigDecimal.ZERO);
        var third = net.subtract(SECOND_LIMIT).max(BigDecimal.ZERO);
        return first.multiply(firstRate).add(second.multiply(secondRate)).add(third.multiply(thirdRate))
                .setScale(2, RoundingMode.HALF_UP);
    }
}
