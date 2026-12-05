package com.pawneighbors.foster.institution.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record EnvironmentMediaRequest(@NotNull @Size(max = 100) List<@NotNull @Positive Long> fileIds) {
}
