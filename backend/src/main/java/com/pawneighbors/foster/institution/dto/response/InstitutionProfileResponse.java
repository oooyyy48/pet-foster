package com.pawneighbors.foster.institution.dto.response;

import com.pawneighbors.foster.institution.model.InstitutionStatus;
import java.math.BigDecimal;
import java.util.List;
import tools.jackson.databind.JsonNode;

public record InstitutionProfileResponse(String id, String name, String description, String cityCode, String address,
                                         BigDecimal longitude, BigDecimal latitude, String coordinateSystem, String timeZone,
                                         String contactName, String contactPhone, JsonNode openingHours,
                                         InstitutionStatus status, List<String> environmentImages) {
}
