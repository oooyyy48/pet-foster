package com.pawneighbors.foster.institution.controller;

import com.pawneighbors.foster.common.model.StayRange;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.dto.request.DayCapacityRequest;
import com.pawneighbors.foster.institution.dto.request.ServicePackageRequest;
import com.pawneighbors.foster.institution.dto.request.ServiceStatusRequest;
import com.pawneighbors.foster.institution.dto.response.CapacityDayResponse;
import com.pawneighbors.foster.institution.dto.response.ServicePackageResponse;
import com.pawneighbors.foster.institution.service.ServiceCapacityService;
import com.pawneighbors.foster.institution.service.ServicePackageService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/institution/services")
public class InstitutionServiceController {
    private final ServicePackageService packages;
    private final ServiceCapacityService capacity;

    public InstitutionServiceController(ServicePackageService packages, ServiceCapacityService capacity) {
        this.packages = packages;
        this.capacity = capacity;
    }

    @GetMapping
    public ApiResponse<PageResult<ServicePackageResponse>> list(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize,
            @RequestParam(defaultValue = "false") boolean archived) {
        return ApiResponse.success(packages.list(actor, page, pageSize, archived));
    }

    @GetMapping("/{id}")
    public ApiResponse<ServicePackageResponse> detail(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(packages.get(actor, id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ServicePackageResponse> create(@AuthenticationPrincipal CurrentActor actor,
            @Valid @RequestBody ServicePackageRequest request) {
        return ApiResponse.success(packages.create(actor, request));
    }

    @PutMapping("/{id}")
    public ApiResponse<ServicePackageResponse> update(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody ServicePackageRequest request) {
        return ApiResponse.success(packages.update(actor, id, request));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<ServicePackageResponse> changeStatus(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody ServiceStatusRequest request) {
        return ApiResponse.success(packages.setStatus(actor, id, request.status()));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<ServicePackageResponse> archive(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id) {
        return ApiResponse.success(packages.archive(actor, id));
    }

    @PostMapping("/{id}/restore")
    public ApiResponse<ServicePackageResponse> restore(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id) {
        return ApiResponse.success(packages.restore(actor, id));
    }

    @GetMapping("/{id}/capacity-days")
    public ApiResponse<List<CapacityDayResponse>> days(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @RequestParam LocalDate checkIn, @RequestParam LocalDate checkOut) {
        return ApiResponse.success(capacity.list(actor, id, new StayRange(checkIn, checkOut)));
    }

    @PutMapping("/{id}/capacity-days")
    public ApiResponse<List<CapacityDayResponse>> setDays(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @Valid @RequestBody DayCapacityRequest request) {
        return ApiResponse.success(capacity.set(actor, id, request));
    }
}
