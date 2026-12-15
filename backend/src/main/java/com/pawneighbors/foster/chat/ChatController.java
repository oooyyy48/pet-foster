package com.pawneighbors.foster.chat;

import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.notification.service.NotificationService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ChatController {
    private final ChatService chat;
    private final ChatDirectory directory;
    private final NotificationService notices;

    public ChatController(ChatService chat,ChatDirectory directory,NotificationService notices) {
        this.chat=chat;
        this.directory=directory;
        this.notices=notices;
    }

    record Open(Long institutionId,Long orderId) {}
    record Read(List<Long> messageIds) {}
    record Counts(long count,long chat,long notifications) {}

    @GetMapping("/messages/unread-count")
    public ApiResponse<Counts> counts(@AuthenticationPrincipal CurrentActor actor) {
        long business=notices.unread(actor.id()),messages=directory.unread(actor);
        return ApiResponse.success(new Counts(business+messages,messages,business));
    }

    @GetMapping("/chat/conversations")
    public ApiResponse<?> list(@AuthenticationPrincipal CurrentActor actor) {
        return ApiResponse.success(directory.list(actor));
    }

    @PostMapping("/chat/conversations")
    public ApiResponse<?> open(@AuthenticationPrincipal CurrentActor actor,@RequestBody Open target) {
        return ApiResponse.success(directory.open(actor,target.institutionId(),target.orderId()));
    }

    @GetMapping("/chat/conversations/{id}/channels")
    public ApiResponse<?> topics(@AuthenticationPrincipal CurrentActor actor,@PathVariable long id) {
        return ApiResponse.success(directory.channels(actor,id));
    }

    @GetMapping("/chat/search")
    public ApiResponse<?> search(@AuthenticationPrincipal CurrentActor actor,@RequestParam String q) {
        return ApiResponse.success(directory.search(actor,q));
    }

    @GetMapping("/chat/channels/{id}/messages")
    public ApiResponse<?> history(@AuthenticationPrincipal CurrentActor actor,@PathVariable long id,
            @RequestParam(required=false) @Positive Long before,@RequestParam(required=false) @jakarta.validation.constraints.PositiveOrZero Long after,
            @RequestParam(required=false) @Positive Long around) {
        return ApiResponse.success(chat.history(actor,id,before,after,around));
    }

    @PostMapping("/chat/channels/{id}/messages")
    public ApiResponse<?> send(@AuthenticationPrincipal CurrentActor actor,@PathVariable long id,
                               @RequestBody ChatService.Send request) {
        return ApiResponse.success(chat.send(actor,id,request));
    }

    @PatchMapping("/chat/channels/{id}/read")
    public ApiResponse<?> read(@AuthenticationPrincipal CurrentActor actor,@PathVariable long id,@RequestBody Read body) {
        chat.read(actor,id,body.messageIds());
        return ApiResponse.success(true);
    }

    @PostMapping("/chat/messages/{id}/recall")
    public ApiResponse<?> recall(@AuthenticationPrincipal CurrentActor actor,@PathVariable long id) {
        chat.recall(actor,id);
        return ApiResponse.success(true);
    }

    private long booking(CurrentActor actor,long id) {
        return Long.parseLong(directory.open(actor,null,id).channelId());
    }

    @GetMapping("/order-conversations/{id}/messages")
    public ApiResponse<?> legacy(@AuthenticationPrincipal CurrentActor actor,@PathVariable long id,
            @RequestParam(required=false) @Positive Long before,@RequestParam(required=false) @Positive Long after) {
        return ApiResponse.success(chat.history(actor,booking(actor,id),before,after,null));
    }

    @PostMapping("/order-conversations/{id}/messages")
    public ApiResponse<?> legacySend(@AuthenticationPrincipal CurrentActor actor,@PathVariable long id,
                                     @RequestBody ChatService.Send request) {
        return ApiResponse.success(chat.send(actor,booking(actor,id),request));
    }
}
