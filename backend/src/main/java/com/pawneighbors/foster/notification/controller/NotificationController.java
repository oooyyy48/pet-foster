package com.pawneighbors.foster.notification.controller;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.notification.dto.NotificationResponse;
import com.pawneighbors.foster.notification.service.NotificationService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping
    public ApiResponse<PageResult<NotificationResponse>> list(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize,
            @RequestParam(defaultValue = "false") boolean unreadOnly, @RequestParam(required=false) String category) {
        return ApiResponse.success(notifications.list(actor.id(), page, pageSize, unreadOnly,category));
    }

    @PatchMapping("/read-all")
    public ApiResponse<Integer> readAll(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(notifications.readAll(actor.id()));
    }

    @GetMapping("/unread-count")
    public ApiResponse<UnreadCount> unread(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(new UnreadCount(notifications.unread(actor.id())));
    }

    @PatchMapping("/{id}/read")
    public ApiResponse<NotificationResponse> read(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(notifications.read(actor.id(), id));
    }

    public record UnreadCount(long count) {
    }
}
