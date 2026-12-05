package com.pawneighbors.foster.institution.dto.response;

import java.time.LocalDate;

public record CapacityDayResponse(LocalDate stayDate, boolean open, int capacity, int reserved, int available) {
}
