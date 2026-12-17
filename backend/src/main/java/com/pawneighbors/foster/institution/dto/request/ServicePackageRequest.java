package com.pawneighbors.foster.institution.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public record ServicePackageRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_]{0,31}") String petSpecies,
        @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal nightlyPrice,
        @NotNull @Min(0) Integer defaultCapacity,
        @NotBlank @Size(max = 4000) String description,
        @Valid CancellationRuleOverride cancellationRuleOverride,
        @Size(max = 6) List<@NotNull @Positive Long> environmentFileIds,
        @Size(max = 6) List<@NotNull @Positive Long> foodFileIds) {
    public static final int MAX_IMAGES_PER_GROUP = 6;

    public record CancellationRuleOverride(
            @Min(1) Integer version,
            @NotNull @DecimalMin("0") @DecimalMax("1") BigDecimal beforeCheckInRatio,
            @NotNull @DecimalMin("0") @DecimalMax("1") BigDecimal afterCheckInRatio,
            RoundingMode roundingMode) {
    }
}
