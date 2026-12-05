package com.pawneighbors.foster.finance.dto;

import com.pawneighbors.foster.common.web.RequestKeys;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public final class RefundRequests {
    private RefundRequests() {
    }

    public record Apply(@NotBlank @Pattern(regexp = RequestKeys.FORMAT) String requestId,
                        @NotBlank @Size(max = 1000) String reason, BigDecimal requestedAmount) {
    }

    public record Decision(@NotNull Action decision, @NotBlank @Size(max = 1000) String note,
                           BigDecimal approvedAmount, Instant actualCheckoutAt) {
    }

    public enum Action { APPROVED, REJECTED }
}
