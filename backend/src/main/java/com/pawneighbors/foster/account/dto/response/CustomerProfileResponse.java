package com.pawneighbors.foster.account.dto.response;

public record CustomerProfileResponse(String id, String phone, String nickname, String email,
                                      String avatarFileId, String contactPreference) {
}
