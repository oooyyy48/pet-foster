package com.pawneighbors.foster.common.model;

import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.stream.Stream;

public record StayRange(LocalDate checkIn, LocalDate checkOut) {
    public StayRange {
        if (checkIn == null || checkOut == null) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        long days = ChronoUnit.DAYS.between(checkIn, checkOut);
        if (days < 1 || days > 366 || checkIn.getYear() < 1000 || checkOut.getYear() > 9999) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
    }

    public long nights() {
        return ChronoUnit.DAYS.between(checkIn, checkOut);
    }

    public Stream<LocalDate> dates() {
        return checkIn.datesUntil(checkOut);
    }
}
