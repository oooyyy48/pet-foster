package com.pawneighbors.foster.account.controller;

import com.pawneighbors.foster.account.dto.response.AccountResponse;
import com.pawneighbors.foster.account.service.AccountIdentityService;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CurrentAccountController {
    private final AccountIdentityService identities;

    public CurrentAccountController(AccountIdentityService identities) {
        this.identities = identities;
    }

    @GetMapping("/api/v1/me")
    public ApiResponse<AccountResponse> me(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(identities.currentAccount(actor));
    }

    @GetMapping("/api/v1/institution/me")
    public ApiResponse<AccountResponse> institution(@AuthenticationPrincipal CurrentActor actor) {
        return me(actor);
    }
}
