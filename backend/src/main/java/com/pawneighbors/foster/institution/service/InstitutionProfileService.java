package com.pawneighbors.foster.institution.service;

import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.institution.dto.request.EnvironmentMediaRequest;
import com.pawneighbors.foster.institution.dto.request.InstitutionProfileRequest;
import com.pawneighbors.foster.institution.dto.request.InstitutionLocationRequest;
import com.pawneighbors.foster.institution.dto.response.InstitutionProfileResponse;
import com.pawneighbors.foster.institution.entity.InstitutionEntity;
import com.pawneighbors.foster.institution.mapper.InstitutionMapper;
import com.pawneighbors.foster.institution.model.InstitutionStatus;
import com.pawneighbors.foster.media.model.MediaPurpose;
import com.pawneighbors.foster.media.service.MediaService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class InstitutionProfileService {
    private final InstitutionAccess access;
    private final InstitutionMapper institutions;
    private final MediaService media;
    private final ObjectMapper json;

    public InstitutionProfileService(InstitutionAccess access, InstitutionMapper institutions,
                                     MediaService media, ObjectMapper json) {
        this.access = access;
        this.institutions = institutions;
        this.media = media;
        this.json = json;
    }

    public InstitutionProfileResponse get(CurrentActor actor) {
        return response(access.getOwned(actor));
    }

    @Transactional
    public InstitutionProfileResponse update(CurrentActor actor, InstitutionProfileRequest profile) {
        validate(profile);
        var institution = access.lockOwned(actor);
        if (institution.status() != InstitutionStatus.APPROVED || !institution.timeZone().equals(profile.timeZone())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        if ((profile.coordinateSystem() != null && !institution.coordinateSystem().equals(profile.coordinateSystem()))
                || !new InstitutionLocationRequest(profile.cityCode(), profile.address(), profile.longitude(),
                profile.latitude(), institution.coordinateSystem()).matches(institution)) {
            throw new BusinessException(ErrorCode.LOCATION_REVIEW_REQUIRED);
        }
        institutions.updateProfile(institution.id(), profile, json.writeValueAsString(profile.openingHours()));
        return response(institutions.findById(institution.id()));
    }

    @Transactional
    public InstitutionProfileResponse replaceEnvironmentMedia(CurrentActor actor, EnvironmentMediaRequest request) {
        var institution = access.lockOwned(actor);
        List<Long> ids = request.fileIds();
        if (ids.size() > media.maxFilesPerRecord() || new HashSet<>(ids).size() != ids.size()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        for (long id : ids.stream().sorted().toList()) {
            media.requireOwnedUpload(actor.id(), id, MediaPurpose.INSTITUTION_ENVIRONMENT);
        }
        institutions.removeMedia(institution.id());
        for (int position = 0; position < ids.size(); position++) {
            institutions.addMedia(institution.id(), ids.get(position), position);
        }
        return response(institution);
    }

    static void validate(InstitutionProfileRequest profile) {
        if (!ZoneId.getAvailableZoneIds().contains(profile.timeZone())
                || profile.openingHours().values().stream()
                .anyMatch(hours -> !hours.equals("CLOSED") && hours.substring(0, 5).compareTo(hours.substring(6)) >= 0)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
    }

    private InstitutionProfileResponse response(InstitutionEntity institution) {
        long id = institution.id();
        var urls = institutions.mediaIds(id).stream().map(fileId -> "/api/v1/media/" + fileId).toList();
        return new InstitutionProfileResponse(Long.toString(id), institution.name(), institution.description(),
                institution.cityCode(), institution.address(), institution.longitude(), institution.latitude(),
                institution.coordinateSystem(), institution.timeZone(), institution.contactName(), institution.contactPhone(),
                json.readTree(institution.openingHours()), institution.status(), urls);
    }
}
