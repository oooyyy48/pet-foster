package com.pawneighbors.foster.finance.dto;

import com.pawneighbors.foster.common.web.RequestKeys;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public final class FinanceRequests {
    private FinanceRequests() {
    }

    public enum Decision { APPROVED, REJECTED }

    public record Withdraw(@NotNull @Pattern(regexp = RequestKeys.FORMAT) String requestId, @NotNull BigDecimal amount) {
    }

    public record Review(@NotNull Decision decision, @NotBlank @Size(max = 500) String note) {
    }

    public record PublishRule(@Positive int version, @NotNull BigDecimal firstRate, @NotNull BigDecimal secondRate,
                              @NotNull BigDecimal thirdRate, @NotBlank @Size(max = 500) String reason) {
    }
}
