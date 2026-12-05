package com.pawneighbors.foster.institution.dto.request;

import jakarta.validation.constraints.Min;
import java.time.LocalDate;

public record DayCapacityRequest(LocalDate checkIn, LocalDate checkOut, @Min(0) Integer capacity) {
}
