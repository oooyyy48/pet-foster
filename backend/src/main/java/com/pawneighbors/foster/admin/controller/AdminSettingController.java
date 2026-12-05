package com.pawneighbors.foster.admin.controller;

import com.pawneighbors.foster.admin.dto.response.PlatformSettingResponse;
import com.pawneighbors.foster.admin.service.PlatformSettingService;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.admin.dto.request.UpdateSettingRequest;
import com.pawneighbors.foster.admin.model.PlatformSettingKey;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/settings")
public class AdminSettingController {
    private final PlatformSettingService settings;

    public AdminSettingController(PlatformSettingService settings) {
        this.settings = settings;
    }

    @PutMapping("/{key}")
    public ApiResponse<PlatformSettingResponse> update(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable PlatformSettingKey key, @Valid @RequestBody UpdateSettingRequest request) {
        return ApiResponse.success(settings.update(actor, key, request));
    }

    @GetMapping
    public ApiResponse<List<PlatformSettingResponse>> list() {
        return ApiResponse.success(settings.findAll());
    }
}
