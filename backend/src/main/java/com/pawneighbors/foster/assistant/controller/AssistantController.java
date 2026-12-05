package com.pawneighbors.foster.assistant.controller;

import com.pawneighbors.foster.assistant.dto.AssistantRequests;
import com.pawneighbors.foster.assistant.dto.AssistantResponses;
import com.pawneighbors.foster.assistant.model.AssistantTypes.Feedback;
import com.pawneighbors.foster.assistant.service.AssistantChatService;
import com.pawneighbors.foster.assistant.service.AssistantSessions;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/assistant")
public class AssistantController {
    private final AssistantSessions sessions;
    private final AssistantChatService chat;

    public AssistantController(AssistantSessions sessions, AssistantChatService chat) {
        this.sessions = sessions;
        this.chat = chat;
    }

    @PostMapping("/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AssistantResponses.Session> create(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(sessions.create(actor));
    }

    @GetMapping("/conversations")
    public ApiResponse<PageResult<AssistantResponses.Session>> list(@AuthenticationPrincipal CurrentActor actor,
            @RequestParam(defaultValue = "1") @Positive @Max(100_000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ApiResponse.success(sessions.list(actor, page, pageSize));
    }

    @GetMapping("/conversations/{id}")
    public ApiResponse<AssistantResponses.Session> detail(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(sessions.detail(actor, id));
    }

    @PostMapping("/conversations/{id}/close")
    public ApiResponse<AssistantResponses.Session> close(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        return ApiResponse.success(sessions.close(actor, id));
    }

    @GetMapping("/conversations/{id}/messages")
    public ResponseEntity<ApiResponse<PageResult<AssistantResponses.MessageView>>> messages(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @RequestParam(defaultValue = "1") @Positive @Max(100_000) long page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) long pageSize) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(sessions.history(actor, id, page, pageSize)));
    }

    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<AssistantResponses.Chat>> chat(@AuthenticationPrincipal CurrentActor actor,
            @Valid @RequestBody AssistantRequests.Chat request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(chat.chat(actor, request)));
    }

    @GetMapping("/conversations/{id}/runs/{runId}")
    public ResponseEntity<ApiResponse<AssistantResponses.Chat>> run(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @PathVariable @Positive long runId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(sessions.getRun(actor, id, runId)));
    }

    @PutMapping("/conversations/{id}/runs/{runId}/feedback")
    public ResponseEntity<ApiResponse<Feedback>> feedback(@AuthenticationPrincipal CurrentActor actor,
            @PathVariable @Positive long id, @PathVariable @Positive long runId,
            @Valid @RequestBody AssistantRequests.Feedback request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(sessions.saveFeedback(actor, id, runId, request)));
    }
}
