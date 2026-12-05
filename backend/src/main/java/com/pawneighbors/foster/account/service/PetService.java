package com.pawneighbors.foster.account.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.dto.request.PetRequest;
import com.pawneighbors.foster.account.dto.response.PetResponse;
import com.pawneighbors.foster.account.entity.PetEntity;
import com.pawneighbors.foster.account.mapper.PetMapper;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.media.model.MediaPurpose;
import com.pawneighbors.foster.media.service.MediaService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PetService {
    private final PetMapper pets;
    private final GeneratedIdMapper ids;
    private final Clock clock;
    private final MediaService media;

    public PetService(PetMapper pets, GeneratedIdMapper ids, Clock clock, MediaService media) {
        this.pets = pets;
        this.ids = ids;
        this.clock = clock;
        this.media = media;
    }

    public PageResult<PetResponse> list(CurrentActor actor, long page, long size, boolean includeArchived) {
        actor.requireRole(AccountRole.CUSTOMER);
        var result = pets.list(new Page<>(page, size), actor.id(), includeArchived);
        return new PageResult<>(result.getRecords().stream().map(PetEntity::toResponse).toList(), result.getTotal(), page, size);
    }

    public PetEntity findOwnedPet(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.CUSTOMER);
        var pet = pets.findOwned(id, actor.id());
        if (pet == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return pet;
    }

    @Transactional
    public PetResponse create(CurrentActor actor, PetRequest pet) {
        actor.requireRole(AccountRole.CUSTOMER);
        validate(actor, pet);
        pets.insert(actor.id(), pet);
        return findOwnedPet(actor, ids.lastInsertId()).toResponse();
    }

    @Transactional
    public PetResponse update(CurrentActor actor, long id, PetRequest pet) {
        actor.requireRole(AccountRole.CUSTOMER);
        validate(actor, pet);
        pets.update(id, actor.id(), pet);
        var result = findOwnedPet(actor, id);
        if (result.archivedAt() != null) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        return result.toResponse();
    }

    @Transactional
    public void archive(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.CUSTOMER);
        if (pets.archive(id, actor.id(), LocalDateTime.now(clock)) == 0) {
            findOwnedPet(actor, id);
        }
    }

    private void validate(CurrentActor actor, PetRequest pet) {
        if (pet.birthDate() != null && (pet.birthDate().getYear() < 1000 || pet.birthDate().isAfter(LocalDate.now(clock)))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        if (pet.photoFileId() != null) {
            media.requireOwnedUpload(actor.id(), pet.photoFileId(), MediaPurpose.PET_PHOTO);
        }
    }
}
