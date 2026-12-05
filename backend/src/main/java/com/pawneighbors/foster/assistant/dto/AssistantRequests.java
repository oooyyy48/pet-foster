package com.pawneighbors.foster.assistant.dto;

import com.pawneighbors.foster.assistant.model.AssistantTypes.FeedbackRating;
import com.pawneighbors.foster.assistant.model.AssistantTypes.FeedbackReason;
import com.pawneighbors.foster.common.web.RequestKeys;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public final class AssistantRequests {
    private AssistantRequests() {
    }

    public record Chat(@NotNull @Positive Long conversationId, @NotBlank @Pattern(regexp = RequestKeys.FORMAT) String requestId,
                       @NotBlank @Size(max = 1000) String message, @Positive Long orderId,
                       @Size(max = 64) String category) {
    }

    public record Knowledge(@NotBlank @Size(max = 64) String category, @NotBlank @Size(max = 255) String question,
                            @NotBlank @Size(max = 2000) String answer, @Size(max = 512) String keywords,
                            @NotNull Boolean enabled, @NotBlank @Size(max = 1000) String reason) {
    }

    public record Enabled(@NotNull Boolean enabled, @NotBlank @Size(max = 1000) String reason) {
    }

    public record ReadMessages(@NotBlank @Size(max = 1000) String reason) {
    }

    public record Feedback(@NotNull FeedbackRating rating, FeedbackReason reason) {
    }
}
