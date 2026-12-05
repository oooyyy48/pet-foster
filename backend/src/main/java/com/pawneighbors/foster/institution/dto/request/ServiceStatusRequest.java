package com.pawneighbors.foster.institution.dto.request;

import com.pawneighbors.foster.institution.model.ServiceStatus;
import jakarta.validation.constraints.NotNull;

public record ServiceStatusRequest(@NotNull ServiceStatus status) {
}
