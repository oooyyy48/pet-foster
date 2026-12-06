package com.pawneighbors.foster.booking.controller;

import com.pawneighbors.foster.booking.dto.AdminOrderRequests;
import com.pawneighbors.foster.booking.dto.OrderResponses;
import com.pawneighbors.foster.booking.model.OrderException;
import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.booking.service.OrderCommandService;
import com.pawneighbors.foster.booking.service.OrderFulfillmentService;
import com.pawneighbors.foster.booking.service.OrderQueryService;
import com.pawneighbors.foster.booking.service.OrderRefundService;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.finance.dto.RefundResponse;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/orders")
public class AdminOrderController {
    private final OrderQueryService queries;
    private final OrderCommandService commands;
    private final OrderFulfillmentService fulfillment;
    private final OrderRefundService refunds;

    public AdminOrderController(OrderQueryService queries, OrderCommandService commands,
                                OrderFulfillmentService fulfillment, OrderRefundService refunds) {
        this.queries = queries;
        this.commands = commands;
        this.fulfillment = fulfillment;
        this.refunds = refunds;
    }

    @GetMapping
    public ApiResponse<PageResult<OrderResponses.Summary>> list(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) @Size(max = 64) String orderNo,
            @RequestParam(required = false) @Positive Long institutionId,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) OrderException exception,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(queries.adminList(actor, orderNo, institutionId, status, exception, page, pageSize));
    }

    @GetMapping("/{id}")
    public ApiResponse<OrderResponses.Detail> detail(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(queries.adminDetail(actor, id));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<OrderResponses.Summary> cancel(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody AdminOrderRequests.Action request) {
        return ApiResponse.success(commands.cancelException(actor, id, request.reason()));
    }

    @PostMapping("/{id}/refund-requests")
    public ApiResponse<RefundResponse> refund(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody AdminOrderRequests.Refund request) {
        return ApiResponse.success(refunds.applyForNoShow(actor, id, request.requestId(), request.reason()));
    }

    @PostMapping("/{id}/check-out")
    public ApiResponse<OrderResponses.Summary> checkOut(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody AdminOrderRequests.Checkout request) {
        return ApiResponse.success(fulfillment.completeOverdue(actor, id, request.reason(), request.actualCheckoutAt()));
    }

    @PostMapping("/{id}/late-check-in")
    public ApiResponse<OrderResponses.Summary> lateCheckIn(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody AdminOrderRequests.Action request) {
        return ApiResponse.success(fulfillment.registerLateArrival(actor, id, request.reason()));
    }
}
