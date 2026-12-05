package com.pawneighbors.foster.account.service;

import com.pawneighbors.foster.account.dto.response.AccountResponse;
import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.service.SiteOwnerService;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;

@Service
public class AccountIdentityService {
    private final AccountMapper accounts;

    private final SiteOwnerService owners;

    public AccountIdentityService(AccountMapper accounts, SiteOwnerService owners) {
        this.accounts = accounts;
        this.owners = owners;
    }

    public CurrentActor findSessionActor(long id, long version) {
        return accounts.findSessionActor(id, version);
    }

    public CurrentActor findActiveActor(long id) {
        return accounts.findActiveActor(id);
    }

    public AccountResponse currentAccount(CurrentActor actor) {
        var account = accounts.findActiveProfile(actor.id());
        if (account == null) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        }
        return AccountResponse.from(account, actor.role() == AccountRole.ADMIN && owners.isOwner(actor.id()));
    }
}
