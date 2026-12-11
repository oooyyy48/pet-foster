package com.pawneighbors.foster.institution.service;

import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.institution.entity.InstitutionEntity;
import com.pawneighbors.foster.institution.mapper.InstitutionMapper;
import com.pawneighbors.foster.institution.mapper.InstitutionStaffMapper;
import com.pawneighbors.foster.institution.model.InstitutionStatus;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InstitutionAccess {
    private final AccountMapper accounts;
    private final InstitutionMapper institutions;
    private final InstitutionStaffMapper staff;

    public InstitutionAccess(AccountMapper accounts, InstitutionMapper institutions, InstitutionStaffMapper staff) {
        this.accounts = accounts;
        this.institutions = institutions;
        this.staff = staff;
    }

    public long ownerAccountId(long institutionId) {
        return requirePresent(institutions.findById(institutionId)).ownerAccountId();
    }

    public InstitutionEntity getOwned(CurrentActor actor) {
        requireManager(actor);
        return requirePresent(institutions.findOwned(actor.id()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public InstitutionEntity lockOptionalOwned(CurrentActor actor) {
        requireManager(actor);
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
        if (account == null || account.getRole() != AccountRole.INSTITUTION || account.getStatus() != AccountStatus.ACTIVE
                || account.getStaffInstitutionId() != null) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
    }

    public InstitutionEntity memberInstitution(CurrentActor actor) {
        actor.requireRole(AccountRole.INSTITUTION);
        if (!actor.isStaff()) return getOwned(actor);
        if (actor.mustChangePassword()) throw new BusinessException(ErrorCode.FORBIDDEN);
        return requireApproved(institutions.findById(actor.staffInstitutionId()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public InstitutionEntity lockMemberForWork(CurrentActor actor) {
        if (!actor.isStaff()) return lockOwned(actor);
        if (actor.mustChangePassword()) throw new BusinessException(ErrorCode.FORBIDDEN);
        lockStaffCredential(actor);
        return requirePresent(institutions.findById(actor.staffInstitutionId()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public InstitutionStaffMapper.Credential lockStaffCredential(CurrentActor actor) {
        actor.requireRole(AccountRole.INSTITUTION);
        if (!actor.isStaff()) throw new BusinessException(ErrorCode.FORBIDDEN);
        var institution = requirePresent(institutions.findById(actor.staffInstitutionId()));
        lockActiveOwner(institution.ownerAccountId());
        requireApproved(institutions.lockById(institution.id()));
        var credential = staff.lockCredential(institution.id(), actor.id());
        if (credential == null || credential.status() != AccountStatus.ACTIVE || credential.staffDisabled()
                || credential.passwordResetRequired() || credential.credentialVersion() != actor.credentialVersion()) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        }
        return credential;
    }

    public static InstitutionEntity requireApproved(InstitutionEntity institution) {
        if (institution == null || institution.status() != InstitutionStatus.APPROVED) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return institution;
    }

    private static void requireManager(CurrentActor actor) {
        actor.requireRole(AccountRole.INSTITUTION);
        if (actor.isStaff()) throw new BusinessException(ErrorCode.FORBIDDEN);
    }

    private InstitutionEntity requirePresent(InstitutionEntity institution) {
        if (institution == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return institution;
    }
}
