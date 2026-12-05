package com.pawneighbors.foster.account.dto.request;

import com.pawneighbors.foster.account.model.AccountStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateAccountStatusRequest(
        @NotNull AccountStatus status,
        @NotBlank @Size(max = 500) String reason) {
}
