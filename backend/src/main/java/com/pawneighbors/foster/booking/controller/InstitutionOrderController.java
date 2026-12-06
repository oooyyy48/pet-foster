package com.pawneighbors.foster.booking.controller;

import com.pawneighbors.foster.booking.dto.OrderRequests;
import com.pawneighbors.foster.booking.dto.OrderResponses;
import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.booking.service.OrderCommandService;
import com.pawneighbors.foster.booking.service.OrderQueryService;
import com.pawneighbors.foster.booking.service.OrderFulfillmentService;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/institution/orders")
public class InstitutionOrderController {
    private final OrderCommandService commands;
    private final OrderQueryService queries;
    private final OrderFulfillmentService fulfillment;

    public InstitutionOrderController(OrderCommandService commands, OrderQueryService queries, OrderFulfillmentService fulfillment) {
        this.commands = commands;
        this.queries = queries;
        this.fulfillment = fulfillment;
    }

    @GetMapping
    public ApiResponse<PageResult<OrderResponses.Summary>> list(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) @Size(max = 80) String keyword,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "CREATED") @Pattern(regexp = "CREATED|CHECK_IN|PRIORITY") String sort) {
        return ApiResponse.success(queries.institutionList(actor, page, pageSize, status, keyword, from, to, sort));
    }

    @GetMapping("/{id}")
    public ApiResponse<OrderResponses.Detail> detail(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(queries.institutionDetail(actor, id));
    }

    @PostMapping("/{id}/check-in")
    public ApiResponse<OrderResponses.Summary> checkIn(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(fulfillment.checkIn(actor, id));
    }

    @PostMapping("/{id}/check-out")
    public ApiResponse<OrderResponses.Summary> checkOut(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(fulfillment.checkOut(actor, id));
    }

    @PostMapping("/{id}/accept")
    public ApiResponse<OrderResponses.Summary> accept(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(commands.accept(actor, id));
    }

    @PostMapping("/{id}/reject")
    public ApiResponse<OrderResponses.Summary> reject(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
                                                     @Valid @RequestBody OrderRequests.Rejection request) {
        return ApiResponse.success(commands.reject(actor, id, request.reason()));
    }
}
