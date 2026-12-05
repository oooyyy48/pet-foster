package com.pawneighbors.foster.admin.service;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.mapper.SiteOwnerMapper;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;

@Service
public class SiteOwnerService {
    private final SiteOwnerMapper owners;

    public SiteOwnerService(SiteOwnerMapper owners) {
        this.owners = owners;
    }

    public boolean isOwner(long accountId) {
        return Long.valueOf(accountId).equals(owners.accountId());
    }

    public void require(CurrentActor actor) {
        actor.requireRole(AccountRole.ADMIN);
        if (!isOwner(actor.id())) throw new BusinessException(ErrorCode.FORBIDDEN);
    }

    public void bind(long accountId) {
        owners.bind(accountId);
        if (!isOwner(accountId)) throw new IllegalStateException("A different site owner is already configured");
    }
}
