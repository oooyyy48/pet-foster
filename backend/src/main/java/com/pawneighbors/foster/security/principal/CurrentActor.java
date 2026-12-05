package com.pawneighbors.foster.security.principal;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;

public record CurrentActor(long id, String phone, AccountRole role) {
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
