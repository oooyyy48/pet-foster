package com.pawneighbors.foster.account.controller;

import com.pawneighbors.foster.account.dto.request.ProfileRequest;
import com.pawneighbors.foster.account.dto.response.CustomerProfileResponse;
import com.pawneighbors.foster.account.service.CustomerProfileService;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me/profile")
public class CustomerProfileController {
    private final CustomerProfileService profiles;

    public CustomerProfileController(CustomerProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public ApiResponse<CustomerProfileResponse> get(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(profiles.get(actor));
    }

    @PutMapping
    public ApiResponse<CustomerProfileResponse> update(@AuthenticationPrincipal CurrentActor actor,
                                                        @Valid @RequestBody ProfileRequest request) {
        return ApiResponse.success(profiles.update(actor, request));
    }

    @PutMapping("/avatar")
    public ApiResponse<CustomerProfileResponse> updateAvatar(@AuthenticationPrincipal CurrentActor actor,
                                                              @Valid @RequestBody AvatarRequest request) {
        return ApiResponse.success(profiles.updateAvatar(actor, request.avatarFileId()));
    }

    public record AvatarRequest(@NotNull @Positive Long avatarFileId) {}
}
