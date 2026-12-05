package com.pawneighbors.foster.account.entity;

import com.pawneighbors.foster.account.dto.response.CustomerProfileResponse;

public record CustomerProfile(long id, String phone, String nickname, String email,
                              Long avatarFileId, String contactPreference) {
    public CustomerProfileResponse toResponse() {
        return new CustomerProfileResponse(Long.toString(id), phone, nickname, email,
                avatarFileId == null ? null : avatarFileId.toString(), contactPreference);
    }
}
