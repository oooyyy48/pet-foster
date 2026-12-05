package com.pawneighbors.foster.institution.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record InstitutionSubmissionRequest(
        @NotNull @Valid InstitutionProfileRequest profile,
        @NotEmpty @Size(max = 100) List<@NotNull @Valid Document> documents) {
    public record Document(@NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_]{0,31}") String documentType,
                           @NotNull @Positive Long fileId) {
    }
}
