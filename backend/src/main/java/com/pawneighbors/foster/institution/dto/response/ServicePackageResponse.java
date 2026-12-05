package com.pawneighbors.foster.institution.dto.response;

import com.pawneighbors.foster.institution.model.ServiceStatus;

public record ServicePackageResponse(String id, String institutionId, String name, String petSpecies, String nightlyPrice,
                                     int defaultCapacity, String description, ServiceStatus status) {
}
