package com.pawneighbors.foster.finance.controller;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.finance.dto.DemoTopupRequest;
import com.pawneighbors.foster.finance.dto.WalletResponses;
import com.pawneighbors.foster.finance.dto.FinanceResponses;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import com.pawneighbors.foster.finance.service.WalletService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/wallet")
public class WalletController {
    private final WalletService wallets;

    public WalletController(WalletService wallets) {
        this.wallets = wallets;
    }

    @GetMapping
    public ApiResponse<WalletResponses.Balance> balance(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(wallets.balance(actor));
    }

    @GetMapping("/ledger")
    public ApiResponse<PageResult<WalletResponses.Entry>> ledger(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "6") @Positive @Max(100) long pageSize,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) @Positive Long institutionId) {
        return ApiResponse.success(wallets.ledger(actor, page, Math.min(pageSize, 6), from, to, institutionId));
    }

    @GetMapping("/institutions")
    public ApiResponse<List<FinanceResponses.Institution>> institutions(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(wallets.institutions(actor));
    }

    @PostMapping("/demo-topups")
    public ApiResponse<WalletResponses.Entry> topup(@AuthenticationPrincipal CurrentActor actor,
                                                     @Valid @RequestBody DemoTopupRequest request) {
        return ApiResponse.success(wallets.topup(actor, request));
    }
}
