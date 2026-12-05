package com.pawneighbors.foster.account.dto.request;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record PetRequest(
        @NotBlank @Size(max = 80) String name,
        @NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_]{0,31}") String species,
        @Size(max = 80) String breed,
        @Positive @Digits(integer = 4, fraction = 2) BigDecimal weightKg,
        LocalDate birthDate,
        @Size(max = 2000) String vaccinationNotes,
        @Size(max = 2000) String specialCareNotes,
        @Positive Long photoFileId) {
}
