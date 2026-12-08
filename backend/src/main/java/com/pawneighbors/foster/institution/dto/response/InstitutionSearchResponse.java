package com.pawneighbors.foster.institution.dto.response;

import java.math.BigDecimal;

public record InstitutionSearchResponse(String id, String name, String summary, String coverImage, String cityCode,
                                        String address, BigDecimal longitude, BigDecimal latitude, String coordinateSystem, BigDecimal ratingAvg,
                                        int ratingCount, String minNightlyPrice, Double distanceKm) {
}
