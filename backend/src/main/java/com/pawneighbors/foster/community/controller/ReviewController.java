package com.pawneighbors.foster.community.controller;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.community.dto.CustomerReviewPage;
import com.pawneighbors.foster.community.dto.ReviewRequests;
import com.pawneighbors.foster.community.dto.ReviewSummary;
import com.pawneighbors.foster.community.dto.ReviewResponse;
import com.pawneighbors.foster.community.service.ReviewService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReviewController {
    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @PostMapping("/orders/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ReviewResponse> create(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
                                              @Valid @RequestBody ReviewRequests.Create request) {
        return ApiResponse.success(reviews.create(actor, id, request));
    }

    @GetMapping("/orders/reviews")
    public ApiResponse<CustomerReviewPage> customer(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "ALL") CustomerReviewPage.Filter filter,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "10") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(reviews.listCustomer(actor, filter, page, pageSize));
    }

    @GetMapping("/orders/{id}/reviews")
    public ApiResponse<ReviewResponse> owned(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(reviews.customerReview(actor, id));
    }

    @GetMapping("/institutions/{id}/reviews")
    public ApiResponse<PageResult<ReviewResponse>> listPublic(@PathVariable @Positive long id,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(reviews.listPublic(id, page, pageSize));
    }

    @GetMapping("/institution/reviews/summary")
    public ApiResponse<ReviewSummary> summary(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(reviews.summary(actor));
    }

    @GetMapping("/institution/reviews")
    public ApiResponse<PageResult<ReviewResponse>> listInstitution(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) Boolean replied,
            @RequestParam(required = false) @Positive @Max(5) Integer stars,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(reviews.listOwned(actor, replied, stars, page, pageSize));
    }

    @PutMapping("/institution/reviews/{id}/reply")
    public ApiResponse<ReviewResponse> reply(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
                                             @Valid @RequestBody ReviewRequests.Reply request) {
        return ApiResponse.success(reviews.reply(actor, id, request));
    }

    @PostMapping("/institution/reviews/{id}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ReviewResponse> report(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
                                              @Valid @RequestBody ReviewRequests.Report request) {
        return ApiResponse.success(reviews.report(actor, id, request));
    }
}
