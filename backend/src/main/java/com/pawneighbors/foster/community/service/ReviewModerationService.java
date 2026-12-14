package com.pawneighbors.foster.community.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.service.AdminAuditService;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.community.dto.AdminReviewResponse;
import com.pawneighbors.foster.community.dto.ReviewSummary;
import com.pawneighbors.foster.community.dto.ReviewModerationRequests;
import com.pawneighbors.foster.community.mapper.ReviewModerationMapper;
import com.pawneighbors.foster.community.mapper.ReviewReportMapper;
import com.pawneighbors.foster.community.model.ReviewReportStatus;
import com.pawneighbors.foster.community.model.ReviewStatus;
import com.pawneighbors.foster.institution.mapper.InstitutionMapper;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class ReviewModerationService {
    private final ReviewModerationMapper reviews;
    private final ReviewReportMapper reports;
    private final InstitutionMapper institutions;
    private final AdminAuditService audit;
    private final ObjectMapper json;

    public ReviewModerationService(ReviewModerationMapper reviews, ReviewReportMapper reports,
                                   InstitutionMapper institutions, AdminAuditService audit, ObjectMapper json) {
        this.reviews = reviews;
        this.reports = reports;
        this.institutions = institutions;
        this.audit = audit;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public ReviewSummary summary(CurrentActor actor) {
        actor.requireRole(AccountRole.ADMIN);
        return reviews.summary();
    }

    @Transactional(readOnly = true)
    public PageResult<AdminReviewResponse> list(CurrentActor actor, ReviewStatus status, Boolean reported,
                                                Long institutionId, String keyword, long page, long size) {
        actor.requireRole(AccountRole.ADMIN);
        String term = keyword == null || keyword.isBlank() ? null : "%"
                + keyword.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        var result = reviews.list(new Page<>(page, size), status, reported, institutionId, term);
        return new PageResult<>(result.getRecords().stream().map(ReviewModerationMapper.AdminRow::toResponse).toList(),
                result.getTotal(), page, size);
    }

    @Transactional
    @PreAuthorize("@adminPermissionService.canOperate(#actor, 'COMPLAINT_RESOLUTION')")
    public AdminReviewResponse decide(CurrentActor actor, long id, ReviewModerationRequests.Decision request) {
        actor.requireRole(AccountRole.ADMIN);
        var review = reviews.lock(id);
        if (review == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        var institution = institutions.lockById(review.institutionId());
        if (institution == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        String note = request.note().strip();
        switch (request.action()) {
            case HIDE -> {
                if (review.status() != ReviewStatus.VISIBLE || reviews.hide(id, actor.id(), note) != 1) {
                    throw new BusinessException(ErrorCode.STATE_CONFLICT);
                }
                reports.resolvePendingForReview(id, ReviewReportStatus.ACCEPTED, actor.id(), note);
                institutions.recalculateRating(institution.id());
                audit.append(actor, "REVIEW_HIDDEN", "REVIEW", id, note, json.createObjectNode()
                        .put("institutionId", institution.id()).put("reportDecision", "ACCEPTED"));
            }
            case RESTORE -> {
                if (review.status() != ReviewStatus.HIDDEN || reviews.restore(id) != 1) {
                    throw new BusinessException(ErrorCode.STATE_CONFLICT);
                }
                institutions.recalculateRating(institution.id());
                audit.append(actor, "REVIEW_RESTORED", "REVIEW", id, note, json.createObjectNode()
                        .put("institutionId", institution.id()));
            }
            case DISMISS_REPORTS -> {
                if (reports.resolvePendingForReview(id, ReviewReportStatus.DISMISSED, actor.id(), note) == 0) {
                    throw new BusinessException(ErrorCode.STATE_CONFLICT);
                }
                audit.append(actor, "REVIEW_REPORTS_DISMISSED", "REVIEW", id, note, json.createObjectNode()
                        .put("institutionId", institution.id()));
            }
        }
        return reviews.find(id).toResponse();
    }
}
