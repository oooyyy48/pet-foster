package com.pawneighbors.foster.admin.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

public record UpdateSettingRequest(@NotNull @Positive Integer version, @NotNull JsonNode value,
                                   @NotBlank @Size(max = 1000) String reason) {
}
