package com.pawneighbors.foster.account.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateAdminRequest(@NotBlank @Size(max = 32) String phone,
                                 @NotBlank @Size(max = 72) String password,
                                 @Size(max = 80) String nickname,
                                 @NotBlank @Size(max = 500) String reason) {
}
