package com.pawneighbors.foster.account.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ProfileRequest(
        @Size(max = 80) String nickname,
        @Email @Size(max = 254) String email,
        @Positive Long avatarFileId,
        @Size(max = 64) String contactPreference) {
}
