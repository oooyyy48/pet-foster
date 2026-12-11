package com.pawneighbors.foster.security.principal;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import org.apache.ibatis.annotations.AutomapConstructor;

public record CurrentActor(long id, String phone, AccountRole role, Long staffInstitutionId,
                           boolean mustChangePassword, long credentialVersion) {
    @AutomapConstructor
    public CurrentActor {}

    public CurrentActor(long id, String phone, AccountRole role) {
        this(id, phone, role, null, false, 0);
    }

    public boolean isStaff() {
        return staffInstitutionId != null;
    }

    public void requireRole(AccountRole required) {
        if (role != required) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }

    public void requireOwnership(long ownerId) {
        if (id != ownerId) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
    }
}
