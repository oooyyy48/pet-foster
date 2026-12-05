package com.pawneighbors.foster.institution.controller;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.dto.request.ReviewDecisionRequest;
import com.pawneighbors.foster.institution.dto.response.InstitutionReviewResponse;
import com.pawneighbors.foster.institution.model.InstitutionStatus;
import com.pawneighbors.foster.institution.service.InstitutionReviewService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/institutions/reviews")
public class AdminInstitutionReviewController {
    private final InstitutionReviewService reviews;

    public AdminInstitutionReviewController(InstitutionReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping
    public ApiResponse<PageResult<InstitutionReviewResponse>> queue(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "PENDING") InstitutionStatus status,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(reviews.queue(actor, status, page, pageSize));
    }

    @GetMapping("/{id}")
    public ApiResponse<InstitutionReviewResponse> detail(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(reviews.adminDetail(actor, id));
    }

    @PatchMapping("/{id}")
    public ApiResponse<InstitutionReviewResponse> decide(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody ReviewDecisionRequest request) {
        return ApiResponse.success(reviews.decide(actor, id, request));
    }
}
