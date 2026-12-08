package com.pawneighbors.foster.institution.entity;

import com.pawneighbors.foster.institution.dto.response.InstitutionSearchResponse;
import java.math.BigDecimal;

public record InstitutionSearchRow(long id, String name, String summary, String cityCode, String address,
                                   BigDecimal longitude, BigDecimal latitude, String coordinateSystem, BigDecimal ratingAvg, int ratingCount,
                                   BigDecimal minNightlyPrice, Double distanceKm, Long coverFileId) {
    public InstitutionSearchResponse toResponse() {
        String cover = coverFileId == null ? null : "/api/v1/institutions/" + id + "/media/" + coverFileId;
        return new InstitutionSearchResponse(Long.toString(id), name, summary, cover, cityCode, address, longitude,
                latitude, coordinateSystem, ratingAvg, ratingCount, minNightlyPrice.toPlainString(), distanceKm);
    }
}
