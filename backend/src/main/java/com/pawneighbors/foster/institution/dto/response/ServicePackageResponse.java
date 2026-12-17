package com.pawneighbors.foster.institution.dto.response;

import com.pawneighbors.foster.institution.model.ServiceStatus;
import java.util.List;
import tools.jackson.databind.JsonNode;

public record ServicePackageResponse(String id, String institutionId, String name, String petSpecies, String nightlyPrice,
                                     int defaultCapacity, String description, ServiceStatus status, Integer bookableDays,
                                     JsonNode cancellationRuleOverride, List<String> environmentImages,
                                     List<String> foodImages) {
}
