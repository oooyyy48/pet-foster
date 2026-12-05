package com.pawneighbors.foster.account.dto.request;

import com.pawneighbors.foster.account.model.AccountRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(max = 32) String phone,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotNull AccountRole role,
        @Size(max = 80) String nickname,
        @Email @Size(max = 254) String email,
        @Size(max = 72) String confirmPassword) {
}
