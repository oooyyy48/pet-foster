package com.pawneighbors.foster.institution.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record InstitutionSearchRequest(
        @Pattern(regexp = "[0-9]{6}") String cityCode,
        @Size(max = 80) String keyword,
        @Pattern(regexp = "[A-Z][A-Z0-9_]{0,31}") String petSpecies,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal minPrice,
        @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal maxPrice,
        @DecimalMin("0") @DecimalMax("5") BigDecimal minRating,
        LocalDate checkIn, LocalDate checkOut,
        @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6) BigDecimal longitude,
        @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 2, fraction = 6) BigDecimal latitude,
        @DecimalMin("0.001") @DecimalMax("20040") BigDecimal radiusKm,
        @Pattern(regexp = "GCJ02") String coordinateSystem,
        @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6) BigDecimal west,
        @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 2, fraction = 6) BigDecimal south,
        @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6) BigDecimal east,
        @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 2, fraction = 6) BigDecimal north,
        Sort sort) {
    public enum Sort { RATING, PRICE, DISTANCE }
}
