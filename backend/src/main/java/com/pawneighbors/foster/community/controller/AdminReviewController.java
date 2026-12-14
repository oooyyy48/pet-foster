package com.pawneighbors.foster.community.controller;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.community.dto.AdminReviewResponse;
import com.pawneighbors.foster.community.dto.ReviewSummary;
import com.pawneighbors.foster.community.dto.ReviewModerationRequests;
import com.pawneighbors.foster.community.model.ReviewStatus;
import com.pawneighbors.foster.community.service.ReviewModerationService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/reviews")
public class AdminReviewController {
    private final ReviewModerationService reviews;

    public AdminReviewController(ReviewModerationService reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/summary")
    public ApiResponse<ReviewSummary> summary(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(reviews.summary(actor));
    }

    @GetMapping
    public ApiResponse<PageResult<AdminReviewResponse>> list(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) ReviewStatus status,
            @RequestParam(required = false) Boolean reported,
            @RequestParam(required = false) @Positive Long institutionId,
            @RequestParam(required = false) @Size(max = 80) String keyword,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(reviews.list(actor, status, reported, institutionId, keyword, page, pageSize));
    }

    @PatchMapping("/{id}")
    public ApiResponse<AdminReviewResponse> decide(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody ReviewModerationRequests.Decision request) {
        return ApiResponse.success(reviews.decide(actor, id, request));
    }
}
