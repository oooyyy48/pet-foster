package com.pawneighbors.foster.media.model;

import com.pawneighbors.foster.account.model.AccountRole;

public enum MediaPurpose {
    CHAT_IMAGE(null),
    AVATAR(AccountRole.CUSTOMER),
    PET_PHOTO(AccountRole.CUSTOMER),
    INSTITUTION_ENVIRONMENT(AccountRole.INSTITUTION),
    INSTITUTION_DOCUMENT(AccountRole.INSTITUTION),
    HEALTH_RECORD(AccountRole.INSTITUTION),
    SERVICE_PACKAGE_IMAGE(AccountRole.INSTITUTION);

    private final AccountRole uploaderRole;

    MediaPurpose(AccountRole uploaderRole) {
        this.uploaderRole = uploaderRole;
    }

    public AccountRole uploaderRole() {
        return uploaderRole;
    }
}
