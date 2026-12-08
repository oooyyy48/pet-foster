package com.pawneighbors.foster.institution.service;

import org.springframework.security.access.prepost.PreAuthorize;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.service.AdminAuditService;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.dto.request.InstitutionLocationRequest;
import com.pawneighbors.foster.institution.dto.request.InstitutionSubmissionRequest;
import com.pawneighbors.foster.institution.dto.request.ReviewDecisionRequest;
import com.pawneighbors.foster.institution.dto.response.InstitutionReviewResponse;
import com.pawneighbors.foster.institution.entity.InstitutionReviewEntity;
import com.pawneighbors.foster.institution.mapper.InstitutionMapper;
import com.pawneighbors.foster.institution.mapper.InstitutionReviewMapper;
import com.pawneighbors.foster.institution.model.InstitutionStatus;
import com.pawneighbors.foster.institution.model.InstitutionReviewType;
import com.pawneighbors.foster.media.model.MediaPurpose;
import com.pawneighbors.foster.media.service.MediaService;
import com.pawneighbors.foster.notification.service.NotificationOutboxService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.ZoneOffset;
import java.util.Comparator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class InstitutionReviewService {
    private final InstitutionAccess access;
    private final InstitutionMapper institutions;
    private final InstitutionReviewMapper reviews;
    private final MediaService media;
    private final GeneratedIdMapper ids;
    private final NotificationOutboxService outbox;
    private final AdminAuditService audit;
    private final ObjectMapper json;

    public InstitutionReviewService(InstitutionAccess access, InstitutionMapper institutions, InstitutionReviewMapper reviews,
            MediaService media, GeneratedIdMapper ids, NotificationOutboxService outbox, AdminAuditService audit, ObjectMapper json) {
        this.access = access;
        this.institutions = institutions;
        this.reviews = reviews;
        this.media = media;
        this.ids = ids;
        this.outbox = outbox;
        this.audit = audit;
        this.json = json;
    }

    @Transactional
    public InstitutionReviewResponse submit(CurrentActor actor, InstitutionSubmissionRequest request) {
        var profile = request.profile();
        InstitutionProfileService.validate(profile);
        if (!InstitutionLocationRequest.GCJ02.equals(profile.coordinateSystem())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var institution = access.lockOptionalOwned(actor);
        if (institution != null && institution.status() != InstitutionStatus.REJECTED) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        var documents = request.documents();
        if (documents.size() > media.maxFilesPerRecord()
                || documents.stream().map(InstitutionSubmissionRequest.Document::fileId).distinct().count() != documents.size()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        for (var document : documents.stream().sorted(Comparator.comparingLong(InstitutionSubmissionRequest.Document::fileId)).toList()) {
            media.requireOwnedUpload(actor.id(), document.fileId(), MediaPurpose.INSTITUTION_DOCUMENT);
        }
        long institutionId;
        String hours = json.writeValueAsString(profile.openingHours());
        if (institution == null) {
            institutions.insert(actor.id(), profile, hours);
            institutionId = ids.lastInsertId();
        } else {
            institutionId = institution.id();
            institutions.updateOnboardingProfile(institutionId, profile, hours);
            institutions.updateStatus(institutionId, InstitutionStatus.PENDING);
        }
        reviews.insert(institutionId, reviews.nextNumber(institutionId), actor.id(), json.writeValueAsString(profile));
        long reviewId = ids.lastInsertId();
        for (var document : documents) {
            reviews.addDocument(reviewId, document.documentType(), document.fileId());
        }
        outbox.institutionSubmitted(reviewId);
        return response(find(reviewId));
    }

    @Transactional
    public InstitutionReviewResponse submitLocationChange(CurrentActor actor, InstitutionLocationRequest location) {
        var institution = access.lockOwned(actor);
        if (institution.status() != InstitutionStatus.APPROVED) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        var latest = reviews.latestLocationChange(institution.id());
        if (latest != null && latest.status() == InstitutionStatus.PENDING) {
            throw new BusinessException(ErrorCode.LOCATION_REVIEW_PENDING);
        }
        if (location.matches(institution) && location.coordinateSystem().equals(institution.coordinateSystem())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var previous = new InstitutionLocationRequest(institution.cityCode(), institution.address(),
                institution.longitude(), institution.latitude(), institution.coordinateSystem());
        var snapshot = json.createObjectNode().put("name", institution.name()).put("timeZone", institution.timeZone())
                .put("cityCode", location.cityCode()).put("address", location.address())
                .put("longitude", location.longitude()).put("latitude", location.latitude())
                .put("coordinateSystem", location.coordinateSystem());
        reviews.insertLocationChange(institution.id(), reviews.nextNumber(institution.id()), actor.id(),
                json.writeValueAsString(snapshot), json.writeValueAsString(previous));
        long reviewId = ids.lastInsertId();
        outbox.institutionLocationSubmitted(reviewId);
        return response(find(reviewId));
    }

    public InstitutionReviewResponse latestLocationChange(CurrentActor actor) {
        var institution = access.getOwned(actor);
        var latest = reviews.latestLocationChange(institution.id());
        return latest == null ? null : response(latest);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @PreAuthorize("@adminPermissionService.canOperate(#actor, 'INSTITUTION_REVIEW')")
    public InstitutionReviewResponse decide(CurrentActor actor, long id, ReviewDecisionRequest decision) {
        actor.requireRole(AccountRole.ADMIN);
        var review = find(id);
        var candidate = institutions.findById(review.institutionId());
        access.lockActiveOwner(candidate.ownerAccountId());
        var institution = institutions.lockById(candidate.id());
        review = reviews.lock(id);
        boolean locationChange = review.reviewType() == InstitutionReviewType.LOCATION_CHANGE;
        if (review.status() != InstitutionStatus.PENDING
                || institution.status() != (locationChange ? InstitutionStatus.APPROVED : InstitutionStatus.PENDING)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        var status = InstitutionStatus.valueOf(decision.decision().name());
        if (locationChange && status == InstitutionStatus.APPROVED) {
            // Creation takes the same owner/institution locks before inserting an order.
            // Read committed sees orders committed while this decision waited, without locking order rows.
            if (reviews.hasOpenOrders(institution.id())) {
                throw new BusinessException(ErrorCode.LOCATION_CHANGE_HAS_OPEN_ORDERS);
            }
            var snapshot = json.readTree(review.profileSnapshot());
            institutions.updateLocation(institution.id(), new InstitutionLocationRequest(snapshot.path("cityCode").asString(),
                    snapshot.path("address").asString(), snapshot.path("longitude").decimalValue(),
                    snapshot.path("latitude").decimalValue(), snapshot.path("coordinateSystem").asString()));
        }
        reviews.decide(id, actor.id(), status, decision.note());
        if (!locationChange) institutions.updateStatus(institution.id(), status);
        audit.append(actor, locationChange ? "INSTITUTION_LOCATION_REVIEW_DECIDED" : "INSTITUTION_REVIEW_DECIDED",
                "INSTITUTION_REVIEW", id, decision.note(), json.createObjectNode().put("institutionId", institution.id())
                        .put("status", status.name()).put("reviewType", review.reviewType().name()));
        if (locationChange) outbox.institutionLocationReviewed(id, institution.ownerAccountId(), status == InstitutionStatus.APPROVED);
        else outbox.institutionReviewed(id, institution.ownerAccountId(), status == InstitutionStatus.APPROVED);
        return adminResponse(find(id));
    }

    public PageResult<InstitutionReviewResponse> history(CurrentActor actor, long page, long size) {
        return response(reviews.history(new Page<>(page, size), access.getOwned(actor).id()));
    }

    public PageResult<InstitutionReviewResponse> queue(CurrentActor actor, InstitutionStatus status, long page, long size) {
        actor.requireRole(AccountRole.ADMIN);
        return response(reviews.queue(new Page<>(page, size), status));
    }

    public InstitutionReviewResponse adminDetail(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.ADMIN);
        return adminResponse(find(id));
    }

    private InstitutionReviewEntity find(long id) {
        var review = reviews.find(id);
        if (review == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return review;
    }

    private PageResult<InstitutionReviewResponse> response(IPage<InstitutionReviewEntity> result) {
        return new PageResult<>(result.getRecords().stream().map(this::response).toList(),
                result.getTotal(), result.getCurrent(), result.getSize());
    }

    private InstitutionReviewResponse response(InstitutionReviewEntity row) {
        return response(row, row.previousLocation() == null ? null : json.readTree(row.previousLocation()));
    }

    private InstitutionReviewResponse adminResponse(InstitutionReviewEntity row) {
        if (row.reviewType() != InstitutionReviewType.ONBOARDING || row.submissionNo() == 1) return response(row);
        var prior = reviews.previousOnboarding(row.institutionId(), row.submissionNo());
        if (prior == null) return response(row);
        var snapshot = json.readTree(prior.profileSnapshot());
        var location = json.createObjectNode();
        for (var field : new String[]{"address", "cityCode", "longitude", "latitude", "coordinateSystem"}) {
            if (snapshot.hasNonNull(field)) location.set(field, snapshot.get(field));
        }
        return response(row, location);
    }

    private InstitutionReviewResponse response(InstitutionReviewEntity row, JsonNode previousLocation) {
        var documents = reviews.documents(row.id()).stream().map(d -> new InstitutionReviewResponse.Document(
                Long.toString(d.fileId()), d.documentType(), "/api/v1/media/" + d.fileId())).toList();
        return new InstitutionReviewResponse(Long.toString(row.id()), Long.toString(row.institutionId()), row.submissionNo(),
                Long.toString(row.submittedBy()), row.submittedAt().toInstant(ZoneOffset.UTC),
                json.readTree(row.profileSnapshot()), row.status(),
                row.reviewerId() == null ? null : row.reviewerId().toString(),
                row.reviewedAt() == null ? null : row.reviewedAt().toInstant(ZoneOffset.UTC), row.reviewNote(),
                documents, row.reviewType(), previousLocation);
    }
}
