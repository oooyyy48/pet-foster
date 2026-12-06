package com.pawneighbors.foster.booking.controller;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.pawneighbors.foster.booking.dto.OrderRequests;
import com.pawneighbors.foster.booking.dto.OrderResponses;
import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.booking.service.OrderCommandService;
import com.pawneighbors.foster.booking.service.OrderQueryService;
import com.pawneighbors.foster.booking.service.OrderQuoteService;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
public class CustomerOrderController {
    private final OrderQuoteService quotes;
    private final OrderCommandService commands;
    private final OrderQueryService queries;

    public CustomerOrderController(OrderQuoteService quotes, OrderCommandService commands, OrderQueryService queries) {
        this.quotes = quotes;
        this.commands = commands;
        this.queries = queries;
    }

    @PostMapping("/quote")
    public ApiResponse<OrderResponses.Quote> quote(@AuthenticationPrincipal CurrentActor actor,
                                                 @Valid @RequestBody OrderRequests.Quote request) {
        return ApiResponse.success(quotes.quote(actor, request));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<OrderResponses.Summary> create(@AuthenticationPrincipal CurrentActor actor,
                                                     @Valid @RequestBody OrderRequests.Create request) {
        return ApiResponse.success(commands.create(actor, request));
    }

    @GetMapping
    public ApiResponse<PageResult<OrderResponses.Summary>> list(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) @Pattern(regexp = "all|tasks|care|upcoming|history") String group,
            @RequestParam(required = false) @Size(max = 80) String keyword) {
        return ApiResponse.success(queries.customerList(actor, page, pageSize, status, group, keyword));
    }

    @GetMapping("/{id}")
    public ApiResponse<OrderResponses.Detail> detail(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(queries.customerDetail(actor, id));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<OrderResponses.Summary> cancel(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
                                                     @Valid @RequestBody(required = false) OrderRequests.Reason request) {
        return ApiResponse.success(commands.cancel(actor, id, request == null ? null : request.reason()));
    }

    @PostMapping("/{id}/payments/wallet")
    public ApiResponse<OrderResponses.Summary> pay(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(commands.pay(actor, id));
    }
}
