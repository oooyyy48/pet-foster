package com.pawneighbors.foster.finance.controller;

import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.finance.dto.FinanceRequests;
import com.pawneighbors.foster.finance.dto.FinanceResponses;
import com.pawneighbors.foster.finance.service.InstitutionWalletService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/institution/wallet")
public class InstitutionWalletController {
    private final InstitutionWalletService wallet;

    public InstitutionWalletController(InstitutionWalletService wallet) {
        this.wallet = wallet;
    }

    @GetMapping
    public ApiResponse<FinanceResponses.Balance> balance(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(wallet.balance(actor));
    }

    @GetMapping("/ledger")
    public ApiResponse<PageResult<FinanceResponses.Entry>> ledger(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate to,
            @RequestParam(required = false) @Size(max = 64) String orderNo) {
        return ApiResponse.success(wallet.ledger(actor, page, from, to, orderNo));
    }

    @GetMapping("/withdrawals")
    public ApiResponse<PageResult<FinanceResponses.Withdrawal>> withdrawals(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate to) {
        return ApiResponse.success(wallet.withdrawals(actor, page, from, to));
    }

    @PostMapping("/withdrawals")
    public ApiResponse<FinanceResponses.Withdrawal> withdraw(@AuthenticationPrincipal CurrentActor actor,
            @Valid @RequestBody FinanceRequests.Withdraw request) {
        return ApiResponse.success(wallet.withdraw(actor, request));
    }
}
