package com.pawneighbors.foster.institution.entity;

import com.pawneighbors.foster.institution.dto.response.InstitutionSearchResponse;
import java.math.BigDecimal;

public record InstitutionSearchRow(long id, String name, String cityCode, String address, BigDecimal longitude,
                                   BigDecimal latitude, BigDecimal ratingAvg, int ratingCount,
                                   BigDecimal minNightlyPrice, Double distanceKm) {
    public InstitutionSearchResponse toResponse() {
        return new InstitutionSearchResponse(Long.toString(id), name, cityCode, address, longitude, latitude,
                ratingAvg, ratingCount, minNightlyPrice.toPlainString(), distanceKm);
    }
}
