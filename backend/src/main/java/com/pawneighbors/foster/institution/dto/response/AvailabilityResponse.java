package com.pawneighbors.foster.institution.dto.response;

import java.time.LocalDate;
import java.util.List;

public record AvailabilityResponse(String serviceId, String timeZone, LocalDate checkIn, LocalDate checkOut,
                                   boolean bookable, int available, List<Day> days) {
    public record Day(LocalDate stayDate, boolean open, int available) {
    }
}
