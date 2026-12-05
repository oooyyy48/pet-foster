package com.pawneighbors.foster.community.controller;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.community.mapper.FavoriteMapper;
import com.pawneighbors.foster.community.service.FavoriteService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/favorites")
public class FavoriteController {
    private final FavoriteService favorites;

    public FavoriteController(FavoriteService favorites) {
        this.favorites = favorites;
    }

    @GetMapping
    public ApiResponse<PageResult<FavoriteMapper.Item>> list(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(favorites.list(actor, page, pageSize));
    }

    @PutMapping("/{institutionId}")
    public ApiResponse<Void> add(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long institutionId) {
        favorites.add(actor, institutionId);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/{institutionId}")
    public ApiResponse<Void> remove(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long institutionId) {
        favorites.remove(actor, institutionId);
        return ApiResponse.success(null);
    }
}
