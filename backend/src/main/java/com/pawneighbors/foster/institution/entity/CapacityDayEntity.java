package com.pawneighbors.foster.institution.entity;

import java.time.LocalDate;

public record CapacityDayEntity(long id, LocalDate stayDate, int capacity, int reserved) {
}
