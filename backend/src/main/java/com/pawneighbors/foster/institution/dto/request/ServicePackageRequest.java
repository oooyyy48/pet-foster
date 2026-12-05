package com.pawneighbors.foster.institution.dto.request;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ServicePackageRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_]{0,31}") String petSpecies,
        @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal nightlyPrice,
        @NotNull @Min(0) Integer defaultCapacity,
        @NotBlank @Size(max = 4000) String description) {
}
