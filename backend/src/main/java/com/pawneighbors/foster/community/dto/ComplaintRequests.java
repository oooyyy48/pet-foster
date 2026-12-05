package com.pawneighbors.foster.community.dto;

import com.pawneighbors.foster.community.model.ComplaintStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class ComplaintRequests {
    private ComplaintRequests() {
    }

    public record Create(@NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_]{0,31}") String category,
                         @NotBlank @Size(max = 4000) String description) {
    }

    public record Comment(@NotBlank @Size(max = 4000) String content) {
    }

    public record Decision(@NotNull ComplaintStatus status, @NotBlank @Size(max = 4000) String reason) {
    }
}
