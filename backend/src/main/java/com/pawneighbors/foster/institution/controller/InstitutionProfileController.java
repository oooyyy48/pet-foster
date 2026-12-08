package com.pawneighbors.foster.institution.controller;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.dto.request.EnvironmentMediaRequest;
import com.pawneighbors.foster.institution.dto.request.InstitutionProfileRequest;
import com.pawneighbors.foster.institution.dto.request.InstitutionLocationRequest;
import com.pawneighbors.foster.institution.dto.request.InstitutionSubmissionRequest;
import com.pawneighbors.foster.institution.dto.response.InstitutionProfileResponse;
import com.pawneighbors.foster.institution.dto.response.InstitutionReviewResponse;
import com.pawneighbors.foster.institution.service.InstitutionProfileService;
import com.pawneighbors.foster.institution.service.InstitutionReviewService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/institution")
public class InstitutionProfileController {
    private final InstitutionProfileService profiles;
    private final InstitutionReviewService reviews;

    public InstitutionProfileController(InstitutionProfileService profiles, InstitutionReviewService reviews) {
        this.profiles = profiles;
        this.reviews = reviews;
    }

    @GetMapping("/profile")
    public ApiResponse<InstitutionProfileResponse> profile(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(profiles.get(actor));
    }

    @PutMapping("/profile")
    public ApiResponse<InstitutionProfileResponse> update(@AuthenticationPrincipal CurrentActor actor,
            @Valid @RequestBody InstitutionProfileRequest request) {
        return ApiResponse.success(profiles.update(actor, request));
    }

    @PutMapping("/profile/environment-media")
    public ApiResponse<InstitutionProfileResponse> replaceEnvironmentMedia(@AuthenticationPrincipal CurrentActor actor,
            @Valid @RequestBody EnvironmentMediaRequest request) {
        return ApiResponse.success(profiles.replaceEnvironmentMedia(actor, request));
    }

    @PostMapping("/review-submissions")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<InstitutionReviewResponse> submit(@AuthenticationPrincipal CurrentActor actor,
            @Valid @RequestBody InstitutionSubmissionRequest request) {
        return ApiResponse.success(reviews.submit(actor, request));
    }

    @PostMapping("/location-change-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<InstitutionReviewResponse> submitLocationChange(@AuthenticationPrincipal CurrentActor actor,
            @Valid @RequestBody InstitutionLocationRequest request) {
        return ApiResponse.success(reviews.submitLocationChange(actor, request));
    }

    @GetMapping("/location-change-requests/latest")
    public ApiResponse<InstitutionReviewResponse> latestLocationChange(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(reviews.latestLocationChange(actor));
    }

    @GetMapping("/review-submissions")
    public ApiResponse<PageResult<InstitutionReviewResponse>> history(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(reviews.history(actor, page, pageSize));
    }
}
