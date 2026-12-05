package com.pawneighbors.foster.finance.model;

import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

public record FinancePeriod(LocalDateTime start, LocalDateTime end) {
    public static FinancePeriod of(LocalDate from, LocalDate to, ZoneId zone) {
        if (from != null && to != null && from.isAfter(to) || to != null && to.equals(LocalDate.MAX)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        return new FinancePeriod(boundary(from, zone), boundary(to == null ? null : to.plusDays(1), zone));
    }

    private static LocalDateTime boundary(LocalDate date, ZoneId zone) {
        if (date == null) return null;
        if (date.getYear() < 1000 || date.getYear() > 9998) throw new BusinessException(ErrorCode.INVALID_REQUEST);
        return LocalDateTime.ofInstant(date.atStartOfDay(zone).toInstant(), ZoneOffset.UTC);
    }
}
