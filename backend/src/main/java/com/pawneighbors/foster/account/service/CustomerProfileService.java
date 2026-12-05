package com.pawneighbors.foster.account.service;

import com.pawneighbors.foster.account.dto.request.ProfileRequest;
import com.pawneighbors.foster.account.dto.response.CustomerProfileResponse;
import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.account.mapper.CustomerProfileMapper;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.media.model.MediaPurpose;
import com.pawneighbors.foster.media.service.MediaService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerProfileService {
    private final AccountMapper accounts;
    private final CustomerProfileMapper profiles;
    private final MediaService media;

    public CustomerProfileService(AccountMapper accounts, CustomerProfileMapper profiles, MediaService media) {
        this.accounts = accounts;
        this.profiles = profiles;
        this.media = media;
    }

    public CustomerProfileResponse get(CurrentActor actor) {
        actor.requireRole(AccountRole.CUSTOMER);
        var profile = profiles.find(actor.id());
        if (profile == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return profile.toResponse();
    }

    @Transactional
    public CustomerProfileResponse update(CurrentActor actor, ProfileRequest request) {
        lockCustomer(actor);
        if (request.avatarFileId() != null) {
            media.requireOwnedUpload(actor.id(), request.avatarFileId(), MediaPurpose.AVATAR);
        }
        profiles.updateAccount(actor.id(), request);
        profiles.save(actor.id(), request);
        return get(actor);
    }

    @Transactional
    public CustomerProfileResponse updateAvatar(CurrentActor actor, long avatarFileId) {
        lockCustomer(actor);
        media.requireOwnedUpload(actor.id(), avatarFileId, MediaPurpose.AVATAR);
        profiles.saveAvatar(actor.id(), avatarFileId);
        return get(actor);
    }

    private void lockCustomer(CurrentActor actor) {
        actor.requireRole(AccountRole.CUSTOMER);
        var account = accounts.lockById(actor.id());
        if (account == null || account.getStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        }
    }
}
