package com.pawneighbors.foster.institution.service;

import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.institution.entity.InstitutionEntity;
import com.pawneighbors.foster.institution.mapper.InstitutionMapper;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InstitutionAccess {
    private final AccountMapper accounts;
    private final InstitutionMapper institutions;

    public InstitutionAccess(AccountMapper accounts, InstitutionMapper institutions) {
        this.accounts = accounts;
        this.institutions = institutions;
    }

    public long ownerAccountId(long institutionId) {
        return requirePresent(institutions.findById(institutionId)).ownerAccountId();
    }

    public InstitutionEntity getOwned(CurrentActor actor) {
        actor.requireRole(AccountRole.INSTITUTION);
        return requirePresent(institutions.findOwned(actor.id()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public InstitutionEntity lockOptionalOwned(CurrentActor actor) {
        actor.requireRole(AccountRole.INSTITUTION);
        lockActiveOwner(actor.id());
        return institutions.lockOwned(actor.id());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public InstitutionEntity lockOwned(CurrentActor actor) {
        return requirePresent(lockOptionalOwned(actor));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockActiveOwner(long owner) {
        var account = accounts.lockById(owner);
        if (account == null || account.getRole() != AccountRole.INSTITUTION || account.getStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
    }

    private InstitutionEntity requirePresent(InstitutionEntity institution) {
        if (institution == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return institution;
    }
}
