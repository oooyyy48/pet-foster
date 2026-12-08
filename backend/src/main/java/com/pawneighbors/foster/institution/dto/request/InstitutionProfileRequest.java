package com.pawneighbors.foster.institution.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Map;

public record InstitutionProfileRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 4000) String description,
        @NotBlank @Pattern(regexp = "[0-9]{6}") String cityCode,
        @NotBlank @Size(max = 255) String address,
        @NotNull @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6) BigDecimal longitude,
        @NotNull @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 2, fraction = 6) BigDecimal latitude,
        @Pattern(regexp = "GCJ02|LEGACY_UNVERIFIED") String coordinateSystem,
        @NotBlank @Size(max = 64) String timeZone,
        @NotBlank @Size(max = 80) String contactName,
        @NotBlank @Size(max = 32) String contactPhone,
        @NotEmpty @Size(max = 7)
        Map<@Pattern(regexp = "MON|TUE|WED|THU|FRI|SAT|SUN") String,
            @NotNull @Pattern(regexp = "CLOSED|(?:[01][0-9]|2[0-3]):[0-5][0-9]-(?:(?:[01][0-9]|2[0-3]):[0-5][0-9]|24:00)") String> openingHours) {
}
