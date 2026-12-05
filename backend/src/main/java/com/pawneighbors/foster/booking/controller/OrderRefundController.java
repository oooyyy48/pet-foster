package com.pawneighbors.foster.booking.controller;

import com.pawneighbors.foster.booking.service.OrderRefundService;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.finance.dto.RefundRequests;
import com.pawneighbors.foster.finance.dto.RefundResponse;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders/{id}/refund-requests")
public class OrderRefundController {
    private final OrderRefundService refunds;

    public OrderRefundController(OrderRefundService refunds) {
        this.refunds = refunds;
    }

    @GetMapping
    public ApiResponse<List<RefundResponse>> list(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(refunds.listOrder(actor, id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<RefundResponse> apply(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
                                             @Valid @RequestBody RefundRequests.Apply request) {
        return ApiResponse.success(refunds.apply(actor, id, request));
    }
}
