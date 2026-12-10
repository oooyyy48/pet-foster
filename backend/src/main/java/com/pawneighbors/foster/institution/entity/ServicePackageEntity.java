package com.pawneighbors.foster.institution.entity;

import com.pawneighbors.foster.institution.dto.response.ServicePackageResponse;
import com.pawneighbors.foster.institution.model.ServiceStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import tools.jackson.databind.ObjectMapper;

public record ServicePackageEntity(long id, long institutionId, String name, String petSpecies, BigDecimal nightlyPrice,
                                   int defaultCapacity, String description, ServiceStatus status, LocalDateTime archivedAt,
                                   String cancellationRuleOverride) {
    public ServicePackageResponse toResponse(ObjectMapper json) {
        return toResponse(json, null);
    }

    public ServicePackageResponse toResponse(ObjectMapper json, Integer bookableDays) {
        return new ServicePackageResponse(Long.toString(id), Long.toString(institutionId), name, petSpecies,
                nightlyPrice.toPlainString(), defaultCapacity, description, status, bookableDays,
                cancellationRuleOverride == null ? null : json.readTree(cancellationRuleOverride));
    }
}
