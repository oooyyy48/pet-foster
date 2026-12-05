package com.pawneighbors.foster.finance.dto;

import com.pawneighbors.foster.common.web.RequestKeys;
import com.pawneighbors.foster.finance.model.TopupMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

public record DemoTopupRequest(@NotNull @Pattern(regexp = RequestKeys.FORMAT) String requestId,
                               @NotNull BigDecimal amount, TopupMethod method) {
}
