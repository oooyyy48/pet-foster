package com.pawneighbors.foster.assistant.controller;

import com.pawneighbors.foster.assistant.dto.AssistantRequests;
import com.pawneighbors.foster.assistant.dto.AssistantResponses;
import com.pawneighbors.foster.assistant.model.AssistantTypes.ConversationStatus;
import com.pawneighbors.foster.assistant.model.AssistantTypes.Intent;
import com.pawneighbors.foster.assistant.model.AssistantTypes.RunStatus;
import com.pawneighbors.foster.assistant.service.AdminAssistantService;
import com.pawneighbors.foster.assistant.service.AdminAssistantService.KnowledgeView;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/assistant")
public class AdminAssistantController {
    private final AdminAssistantService admin;

    public AdminAssistantController(AdminAssistantService admin) {
        this.admin = admin;
    }

    @GetMapping("/knowledge")
    public ApiResponse<PageResult<KnowledgeView>> knowledge(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) @Size(max = 64) String category, @RequestParam(required = false) Boolean enabled,
            @RequestParam(defaultValue = "1") @Positive @Max(100_000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(admin.knowledge(actor, category, enabled, page, pageSize));
    }

    @GetMapping("/knowledge/{id}")
    public ApiResponse<KnowledgeView> knowledge(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(admin.knowledge(actor, id));
    }

    @PostMapping("/knowledge")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<KnowledgeView> create(@AuthenticationPrincipal CurrentActor actor,
            @Valid @RequestBody AssistantRequests.Knowledge request) {
        return ApiResponse.success(admin.create(actor, request));
    }

    @PutMapping("/knowledge/{id}")
    public ApiResponse<KnowledgeView> update(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
            @Valid @RequestBody AssistantRequests.Knowledge request) {
        return ApiResponse.success(admin.update(actor, id, request));
    }

    @PatchMapping("/knowledge/{id}/enabled")
    public ApiResponse<KnowledgeView> enable(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
            @Valid @RequestBody AssistantRequests.Enabled request) {
        return ApiResponse.success(admin.enable(actor, id, request));
    }

    @GetMapping("/conversations")
    public ApiResponse<PageResult<AssistantResponses.Session>> conversations(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) ConversationStatus status, @RequestParam(required = false) Intent intent,
            @RequestParam(required = false) RunStatus runStatus, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to, @RequestParam(defaultValue = "1") @Positive @Max(100_000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(admin.conversations(actor, status, intent, runStatus, from, to, page, pageSize));
    }

    @GetMapping("/conversations/{id}")
    public ApiResponse<AssistantResponses.Session> conversation(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id) {
        return ApiResponse.success(admin.conversation(actor, id));
    }

    @PostMapping("/conversations/{id}/messages")
    public ResponseEntity<ApiResponse<PageResult<AssistantResponses.MessageView>>> messages(
            @AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
            @Valid @RequestBody AssistantRequests.ReadMessages request,
            @RequestParam(defaultValue = "1") @Positive @Max(100_000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(admin.messages(actor, id, request, page, pageSize)));
    }

    @GetMapping("/runs")
    public ApiResponse<PageResult<AssistantResponses.RunView>> runs(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(required = false) @Positive Long conversationId, @RequestParam(required = false) Intent intent,
            @RequestParam(required = false) RunStatus status, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to, @RequestParam(defaultValue = "1") @Positive @Max(100_000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(admin.runs(actor, conversationId, intent, status, from, to, page, pageSize));
    }

    @GetMapping("/runs/{id}")
    public ApiResponse<AssistantResponses.RunView> run(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(admin.run(actor, id));
    }

    @GetMapping("/health")
    public ApiResponse<AssistantResponses.Health> health(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(admin.health(actor));
    }
}
