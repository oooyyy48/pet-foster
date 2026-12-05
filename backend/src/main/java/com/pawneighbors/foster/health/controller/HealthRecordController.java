package com.pawneighbors.foster.health.controller;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.health.dto.HealthRecordRequest;
import com.pawneighbors.foster.health.dto.HealthRecordResponse;
import com.pawneighbors.foster.health.service.HealthRecordService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class HealthRecordController {
    private final HealthRecordService health;

    public HealthRecordController(HealthRecordService health) {
        this.health = health;
    }

    @GetMapping("/orders/{id}/health-records")
    public ApiResponse<List<HealthRecordResponse>> customerList(@AuthenticationPrincipal CurrentActor actor,
                                                               @PathVariable @Positive long id) {
        return ApiResponse.success(health.customerList(actor, id));
    }

    @GetMapping("/institution/orders/{id}/health-records")
    public ApiResponse<List<HealthRecordResponse>> institutionList(@AuthenticationPrincipal CurrentActor actor,
                                                                  @PathVariable @Positive long id) {
        return ApiResponse.success(health.institutionList(actor, id));
    }

    @PostMapping("/institution/orders/{id}/health-records")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<HealthRecordResponse> create(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody HealthRecordRequest request) {
        return ApiResponse.success(health.create(actor, id, request));
    }
}
