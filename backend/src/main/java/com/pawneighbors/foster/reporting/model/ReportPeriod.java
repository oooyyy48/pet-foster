package com.pawneighbors.foster.reporting.model;

import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

public record ReportPeriod(LocalDate from, LocalDate to, ZoneId zone) {
    public static ReportPeriod resolve(LocalDate from, LocalDate to, ZoneId zone, Instant now) {
        if (from == null && to == null) {
            var today = now.atZone(zone).toLocalDate();
            return new ReportPeriod(today.minusDays(6), today, zone);
        }
        if (from == null || to == null || from.isAfter(to) || from.getYear() < 1000 || to.getYear() > 9998
                || ChronoUnit.DAYS.between(from, to) >= 366) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        return new ReportPeriod(from, to, zone);
    }

    public List<Day> windows() {
        return from.datesUntil(to.plusDays(1)).map(this::window).toList();
    }

    public Day window(LocalDate day) {
        return new Day(day, midnightUtc(day), midnightUtc(day.plusDays(1)));
    }

    private LocalDateTime midnightUtc(LocalDate date) {
        return date.atStartOfDay(zone).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    public record Day(LocalDate date, LocalDateTime startUtc, LocalDateTime endUtc) {
    }
}
