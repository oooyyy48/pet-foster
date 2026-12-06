package com.pawneighbors.foster.account.controller;

import com.pawneighbors.foster.account.dto.request.UpdateAccountStatusRequest;
import com.pawneighbors.foster.account.dto.request.CreateAdminRequest;
import com.pawneighbors.foster.account.dto.response.AccountResponse;
import com.pawneighbors.foster.account.service.AdminAccountCreationService;
import org.springframework.web.bind.annotation.PostMapping;
import com.pawneighbors.foster.account.dto.response.AdminAccountResponse;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.account.service.AccountStatusService;
import com.pawneighbors.foster.account.service.AdminAccountQueryService;
import com.pawneighbors.foster.admin.model.AdminPermission;
import com.pawneighbors.foster.admin.service.AdminPermissionService;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import com.pawneighbors.foster.common.web.PageResult;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/accounts")
public class AdminAccountController {
    private final AccountStatusService accounts;
    private final AdminAccountQueryService queries;

    private final AdminAccountCreationService creation;
    private final AdminPermissionService permissions;

    public AdminAccountController(AccountStatusService accounts, AdminAccountQueryService queries,
                                  AdminAccountCreationService creation, AdminPermissionService permissions) {
        this.accounts = accounts;
        this.queries = queries;
        this.creation = creation;
        this.permissions = permissions;
    }

    public record OperationPermission(@NotNull Boolean enabled, @NotBlank @Size(max = 1000) String reason) {
    }

    @PatchMapping("/{id}/operation-permissions/{permission}")
    public ApiResponse<Void> configurePermission(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @PathVariable AdminPermission permission,
            @Valid @RequestBody OperationPermission request) {
        permissions.setOperation(actor, id, permission, request.enabled(), request.reason());
        return ApiResponse.success(null);
    }

    @PostMapping("/administrators")
    public ApiResponse<AccountResponse> create(@AuthenticationPrincipal CurrentActor actor,
                                               @Valid @RequestBody CreateAdminRequest request) {
        return ApiResponse.success(creation.create(actor, request));
    }

    @GetMapping
    public ApiResponse<PageResult<AdminAccountResponse>> list(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) AccountRole role, @RequestParam(required = false) AccountStatus status,
            @RequestParam(required = false) @Size(max = 80) String keyword,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(queries.list(actor, role, status, keyword, page, pageSize));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<AccountStatus> updateStatus(@AuthenticationPrincipal CurrentActor actor,
                                                   @PathVariable @Positive long id,
                                                   @Valid @RequestBody UpdateAccountStatusRequest request) {
        return ApiResponse.success(accounts.update(actor, id, request));
    }
}
