package com.pawneighbors.foster.finance.controller;

import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.finance.dto.FinanceRequests;
import com.pawneighbors.foster.finance.dto.FinanceResponses;
import com.pawneighbors.foster.finance.service.InstitutionWalletService;
import com.pawneighbors.foster.finance.model.CommissionRule;
import com.pawneighbors.foster.finance.service.SettlementService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/finance")
public class AdminFinanceController {
    private final InstitutionWalletService wallet;
    private final SettlementService settlements;

    public AdminFinanceController(InstitutionWalletService wallet, SettlementService settlements) {
        this.wallet = wallet;
        this.settlements = settlements;
    }

    public enum WithdrawalStatus { PENDING, APPROVED, REJECTED }

    @GetMapping("/institutions")
    public ApiResponse<List<FinanceResponses.Institution>> institutions(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(wallet.institutionOptions(actor));
    }

    @GetMapping("/revenue")
    public ApiResponse<FinanceResponses.Revenue> revenue(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) @Positive Long institutionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate to) {
        return ApiResponse.success(wallet.revenue(actor, institutionId, from, to));
    }

    @GetMapping("/ledger")
    public ApiResponse<PageResult<FinanceResponses.Entry>> ledger(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(required = false) @Positive Long institutionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate to) {
        return ApiResponse.success(wallet.commissions(actor, page, institutionId, from, to));
    }

    @GetMapping("/withdrawals")
    public ApiResponse<PageResult<FinanceResponses.Withdrawal>> withdrawals(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(required = false) @Positive Long institutionId,
            @RequestParam(required = false) WithdrawalStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DATE) LocalDate to) {
        return ApiResponse.success(wallet.reviewQueue(actor, page, institutionId,
                status == null ? null : status.name(), from, to));
    }

    @PatchMapping("/withdrawals/{id}")
    public ApiResponse<FinanceResponses.Withdrawal> review(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody FinanceRequests.Review request) {
        return ApiResponse.success(wallet.review(actor, id, request));
    }

    @GetMapping("/commission-rule")
    public ApiResponse<CommissionRule> rule(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(settlements.current(actor));
    }

    @PutMapping("/commission-rule")
    public ApiResponse<CommissionRule> publish(@AuthenticationPrincipal CurrentActor actor,
            @Valid @RequestBody FinanceRequests.PublishRule request) {
        return ApiResponse.success(settlements.publish(actor, request));
    }
}
