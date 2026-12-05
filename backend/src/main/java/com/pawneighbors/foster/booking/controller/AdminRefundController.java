package com.pawneighbors.foster.booking.controller;

import com.pawneighbors.foster.booking.service.OrderRefundService;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.finance.dto.RefundRequests;
import com.pawneighbors.foster.finance.dto.RefundResponse;
import com.pawneighbors.foster.finance.model.RefundStatus;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/refunds")
public class AdminRefundController {
    private final OrderRefundService refunds;

    public AdminRefundController(OrderRefundService refunds) {
        this.refunds = refunds;
    }

    @GetMapping
    public ApiResponse<PageResult<RefundResponse>> list(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "PENDING") RefundStatus status,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(refunds.queue(actor, status, page, pageSize));
    }

    @GetMapping("/{id}")
    public ApiResponse<RefundResponse> detail(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(refunds.detail(actor, id));
    }

    @PatchMapping("/{id}")
    public ApiResponse<RefundResponse> decide(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
                                              @Valid @RequestBody RefundRequests.Decision request) {
        return ApiResponse.success(refunds.decide(actor, id, request));
    }
}
