package com.pawneighbors.foster.community.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ReviewModerationRequests {
    private ReviewModerationRequests() {
    }

    public enum Action {
        HIDE, RESTORE, DISMISS_REPORTS
    }

    public record Decision(@NotNull Action action, @NotBlank @Size(max = 500) String note) {
    }
}
