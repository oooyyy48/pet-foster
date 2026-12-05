package com.pawneighbors.foster.account.dto.response;

import com.pawneighbors.foster.account.entity.AccountEntity;
import com.pawneighbors.foster.account.model.AccountRole;

public record AccountResponse(String id, String phone, AccountRole role, String nickname, String email,
                              String avatarFileId, boolean siteOwner) {
    public static AccountResponse from(AccountEntity account) {
        return from(account, false);
    }

    public static AccountResponse from(AccountEntity account, boolean siteOwner) {
        return new AccountResponse(account.getId().toString(), account.getPhone(), account.getRole(),
                account.getNickname(), account.getEmail(),
                account.getAvatarFileId() == null ? null : account.getAvatarFileId().toString(), siteOwner);
    }
}
