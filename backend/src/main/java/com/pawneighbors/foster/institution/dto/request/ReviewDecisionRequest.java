package com.pawneighbors.foster.institution.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewDecisionRequest(@NotNull Decision decision, @NotBlank @Size(max = 1000) String note) {
    public enum Decision { APPROVED, REJECTED }
}
