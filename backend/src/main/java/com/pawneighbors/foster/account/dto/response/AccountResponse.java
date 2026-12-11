package com.pawneighbors.foster.account.dto.response;

import com.pawneighbors.foster.account.entity.AccountEntity;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.util.List;

public record AccountResponse(String id, String phone, AccountRole role, String nickname, String email,
                              String avatarFileId, boolean siteOwner, String institutionRole, String institutionId,
                              List<String> permissions, boolean mustChangePassword) {
    public static AccountResponse from(AccountEntity account) {
        return from(account, false);
    }

    public static AccountResponse from(AccountEntity account, boolean siteOwner) {
        return from(account, siteOwner, null, null);
    }

    public static AccountResponse from(AccountEntity account, boolean siteOwner, CurrentActor actor, Long institutionId) {
        boolean institution = account.getRole() == AccountRole.INSTITUTION;
        boolean staff = actor != null && actor.isStaff();
        boolean restricted = actor != null && actor.mustChangePassword();
        return new AccountResponse(account.getId().toString(), account.getPhone(), account.getRole(),
                account.getNickname(), account.getEmail(),
                account.getAvatarFileId() == null ? null : account.getAvatarFileId().toString(), siteOwner,
                institution ? (staff ? "STAFF" : "MANAGER") : null, institutionId == null ? null : institutionId.toString(),
                !institution || restricted ? List.of() : staff ? List.of("FULFILLMENT")
                        : List.of("FULFILLMENT", "MANAGE_INSTITUTION", "MANAGE_STAFF"), restricted);
    }
}
