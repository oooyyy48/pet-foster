package com.pawneighbors.foster.community.controller;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.community.dto.ComplaintRequests;
import com.pawneighbors.foster.community.dto.ComplaintResponse;
import com.pawneighbors.foster.community.model.ComplaintStatus;
import com.pawneighbors.foster.community.service.ComplaintService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ComplaintController {
    private final ComplaintService complaints;

    public ComplaintController(ComplaintService complaints) {
        this.complaints = complaints;
    }

    @PostMapping("/orders/{id}/complaints")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ComplaintResponse.Detail> open(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
                                                       @Valid @RequestBody ComplaintRequests.Create request) {
        return ApiResponse.success(complaints.open(actor, id, request));
    }

    @GetMapping("/orders/{id}/complaints")
    public ApiResponse<List<ComplaintResponse>> customerList(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(complaints.customerList(actor, id));
    }

    @GetMapping("/complaints/{id}")
    public ApiResponse<ComplaintResponse.Detail> customerDetail(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(complaints.customerDetail(actor, id));
    }

    @GetMapping("/institution/complaints")
    public ApiResponse<PageResult<ComplaintResponse>> institutionList(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) ComplaintStatus status,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(complaints.institutionList(actor, status, page, pageSize));
    }

    @GetMapping("/institution/complaints/{id}")
    public ApiResponse<ComplaintResponse.Detail> institutionDetail(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(complaints.institutionDetail(actor, id));
    }

    @PostMapping("/institution/complaints/{id}/responses")
    public ApiResponse<ComplaintResponse.Detail> institutionResponse(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody ComplaintRequests.Comment request) {
        return ApiResponse.success(complaints.institutionResponse(actor, id, request));
    }

    @GetMapping("/admin/complaints")
    public ApiResponse<PageResult<ComplaintResponse>> adminList(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) ComplaintStatus status,
            @RequestParam(defaultValue = "false") boolean unresolved,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(complaints.adminList(actor, status, unresolved, page, pageSize));
    }

    @GetMapping("/admin/complaints/{id}")
    public ApiResponse<ComplaintResponse.Detail> adminDetail(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(complaints.adminDetail(actor, id));
    }

    @PostMapping("/admin/complaints/{id}/notes")
    public ApiResponse<ComplaintResponse.Detail> adminNote(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody ComplaintRequests.Comment request) {
        return ApiResponse.success(complaints.adminNote(actor, id, request));
    }

    @PatchMapping("/admin/complaints/{id}")
    public ApiResponse<ComplaintResponse.Detail> decide(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody ComplaintRequests.Decision request) {
        return ApiResponse.success(complaints.decide(actor, id, request));
    }
}
