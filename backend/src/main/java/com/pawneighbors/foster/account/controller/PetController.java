package com.pawneighbors.foster.account.controller;

import com.pawneighbors.foster.account.dto.request.PetRequest;
import com.pawneighbors.foster.account.dto.response.PetResponse;
import com.pawneighbors.foster.account.service.PetService;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/pets")
public class PetController {
    private final PetService pets;

    public PetController(PetService pets) {
        this.pets = pets;
    }

    @GetMapping
    public ApiResponse<PageResult<PetResponse>> list(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ApiResponse.success(pets.list(actor, page, pageSize, includeArchived));
    }

    @GetMapping("/{id}")
    public ApiResponse<PetResponse> get(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(pets.findOwnedPet(actor, id).toResponse());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<PetResponse> create(@AuthenticationPrincipal CurrentActor actor, @Valid @RequestBody PetRequest request) {
        return ApiResponse.success(pets.create(actor, request));
    }

    @PutMapping("/{id}")
    public ApiResponse<PetResponse> update(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
                                           @Valid @RequestBody PetRequest request) {
        return ApiResponse.success(pets.update(actor, id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> archive(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        pets.archive(actor, id);
        return ApiResponse.success(null);
    }
}
