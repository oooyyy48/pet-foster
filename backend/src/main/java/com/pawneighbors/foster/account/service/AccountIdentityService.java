package com.pawneighbors.foster.account.service;

import com.pawneighbors.foster.account.dto.response.AccountResponse;
import com.pawneighbors.foster.account.entity.AccountEntity;
import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.service.SiteOwnerService;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.security.principal.CurrentActor;
import com.pawneighbors.foster.institution.mapper.InstitutionMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountIdentityService {
    private final AccountMapper accounts;

    private final SiteOwnerService owners;
    private final InstitutionMapper institutions;
    private final Clock clock;

    public AccountIdentityService(AccountMapper accounts, SiteOwnerService owners,
                                  InstitutionMapper institutions, Clock clock) {
        this.accounts = accounts;
        this.owners = owners;
        this.institutions = institutions;
        this.clock = clock;
    }

    public CurrentActor findSessionActor(long id, long version) {
        return accounts.findSessionActor(id, version, LocalDateTime.now(clock));
    }

    public CurrentActor findActiveActor(long id) {
        return accounts.findActiveActor(id);
    }

    public AccountResponse currentAccount(CurrentActor actor) {
        var account = accounts.findActiveProfile(actor.id());
        if (account == null) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        }
        return response(account, actor);
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public boolean canStreamAsStaff(CurrentActor actor) {
        var current = findSessionActor(actor.id(), actor.credentialVersion());
        return current != null && !current.mustChangePassword()
                && actor.staffInstitutionId().equals(current.staffInstitutionId());
    }

    AccountResponse response(AccountEntity account, CurrentActor actor) {
        Long institutionId = actor.staffInstitutionId();
        if (actor.role() == AccountRole.INSTITUTION && institutionId == null) {
            var owned = institutions.findOwned(actor.id());
            if (owned != null) institutionId = owned.id();
        }
        return AccountResponse.from(account, actor.role() == AccountRole.ADMIN && owners.isOwner(actor.id()),
                actor, institutionId);
    }
}
