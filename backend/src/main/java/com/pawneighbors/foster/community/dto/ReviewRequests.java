package com.pawneighbors.foster.community.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ReviewRequests {
    private ReviewRequests() {
    }

    public record Create(@NotNull @Min(1) @Max(5) Integer stars, @NotBlank @Size(max = 2000) String content) {
    }

    public record Reply(@NotBlank @Size(max = 2000) String content) {
    }

    public record Report(@NotBlank @Size(max = 500) String reason) {
    }
}
