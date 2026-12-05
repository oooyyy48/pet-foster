package com.pawneighbors.foster.booking.dto;

import com.pawneighbors.foster.common.web.RequestKeys;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class AdminOrderRequests {
    private AdminOrderRequests() {
    }

    public record Action(@NotBlank @Size(max = 1000) String reason) {
    }

    public record Checkout(@NotBlank @Size(max = 1000) String reason, Instant actualCheckoutAt) {
    }

    public record Refund(@NotBlank @Pattern(regexp = RequestKeys.FORMAT) String requestId,
                         @NotBlank @Size(max = 1000) String reason) {
    }
}
