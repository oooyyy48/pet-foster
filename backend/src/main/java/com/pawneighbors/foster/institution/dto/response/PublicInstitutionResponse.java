package com.pawneighbors.foster.institution.dto.response;

import java.math.BigDecimal;
import java.util.List;
import tools.jackson.databind.JsonNode;

public record PublicInstitutionResponse(String id, String name, String description, String cityCode, String address,
                                        BigDecimal longitude, BigDecimal latitude, String coordinateSystem, String timeZone, JsonNode openingHours,
                                        BigDecimal ratingAvg, int ratingCount, List<String> environmentImages,
                                        List<ServicePackageResponse> services) {
}
