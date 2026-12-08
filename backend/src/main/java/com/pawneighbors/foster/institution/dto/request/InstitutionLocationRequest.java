package com.pawneighbors.foster.institution.dto.request;

import com.pawneighbors.foster.institution.entity.InstitutionEntity;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record InstitutionLocationRequest(
        @NotBlank @Pattern(regexp = "[0-9]{6}") String cityCode,
        @NotBlank @Size(max = 255) String address,
        @NotNull @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6) BigDecimal longitude,
        @NotNull @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 2, fraction = 6) BigDecimal latitude,
        @NotBlank @Pattern(regexp = "GCJ02") String coordinateSystem) {
    public static final String GCJ02 = "GCJ02";

    public boolean matches(InstitutionEntity institution) {
        return cityCode.equals(institution.cityCode()) && address.equals(institution.address())
                && longitude.compareTo(institution.longitude()) == 0 && latitude.compareTo(institution.latitude()) == 0;
    }
}
