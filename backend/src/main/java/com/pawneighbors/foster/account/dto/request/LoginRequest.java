package com.pawneighbors.foster.account.dto.request;

import com.pawneighbors.foster.account.model.AccountRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @Size(max = 32) String phone,
        @Size(max = 254) String identifier,
        AccountRole role,
        @NotBlank @Size(max = 72) String password) {
}
