package com.pawneighbors.foster.booking.controller;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.service.AccountIdentityService;
import com.pawneighbors.foster.booking.mapper.OrderMessageMapper;
import com.pawneighbors.foster.booking.mapper.OrderMapper;
import com.pawneighbors.foster.booking.entity.FosterOrder;
import com.pawneighbors.foster.booking.service.OrderQueryService;
import com.pawneighbors.foster.booking.service.OrderMessageEvents;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.ApiResponse;
import com.pawneighbors.foster.common.web.RequestKeys;
import com.pawneighbors.foster.security.principal.CurrentActor;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.notification.mapper.NotificationOutboxMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/order-conversations/{id}/messages")
public class OrderMessageController {
    private final OrderQueryService orders;
    private final OrderMessageMapper messages;
    private final OrderMapper orderRows;
    private final NotificationOutboxMapper outbox;
    private final OrderMessageEvents events;
    private final ApplicationEventPublisher publisher;
    private final InstitutionAccess institutions;
    private final AccountIdentityService identities;

    public OrderMessageController(OrderQueryService orders, OrderMessageMapper messages,
                                  OrderMapper orderRows, NotificationOutboxMapper outbox,
                                  OrderMessageEvents events, ApplicationEventPublisher publisher,
                                  InstitutionAccess institutions, AccountIdentityService identities) {
        this.orders = orders;
        this.messages = messages;
        this.orderRows = orderRows;
        this.outbox = outbox;
        this.events = events;
        this.publisher = publisher;
        this.institutions = institutions;
        this.identities = identities;
    }

    public record Send(@NotBlank @Size(max = 1000) String content,
                       @NotBlank @Pattern(regexp = RequestKeys.FORMAT) String requestId) {
    }

    public record Entry(String id, boolean own, String content, Instant createdAt) {
    }

    @GetMapping
    public ApiResponse<List<Entry>> list(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
            @RequestParam(required = false) @Positive Long after, @RequestParam(required = false) @Positive Long before) {
        var order = requireParticipant(actor, id);
        if (after != null && before != null) throw new BusinessException(ErrorCode.INVALID_REQUEST);
        var rows = after != null ? messages.after(id, after)
                : (before != null ? messages.before(id, before) : messages.latest(id)).reversed();
        return ApiResponse.success(rows.stream().map(row -> view(row, actor, order)).toList());
    }

    @PostMapping
    @Transactional
    public ApiResponse<Entry> send(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id,
                                   @Valid @RequestBody Send request) {
        var order = requireParticipant(actor, id);
        // Preserve commit order for readers fetching messages by increasing ID.
        orderRows.lock(order.id());
        if (actor.isStaff()) institutions.lockMemberForWork(actor);
        String content = request.content().strip();
        messages.insert(id, actor.id(), request.requestId(), content);
        var saved = messages.byRequest(id, actor.id(), request.requestId());
        if (!saved.content().equals(content)) throw new BusinessException(ErrorCode.REQUEST_CONFLICT);
        long recipient = actor.role() == AccountRole.CUSTOMER
                ? orderRows.institutionOwner(order.institutionId()) : order.customerAccountId();
        outbox.notifyOrderMessage(saved.id(), recipient, order.id());
        publisher.publishEvent(new OrderMessageEvents.Changed(id));
        return ApiResponse.success(view(saved, actor, order));
    }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> events(@AuthenticationPrincipal CurrentActor actor, @PathVariable @Positive long id) {
        requireParticipant(actor, id);
        return ResponseEntity.ok().header("X-Accel-Buffering", "no")
                .header("Cache-Control", "no-store").body(events.subscribe(id,
                        () -> !actor.isStaff() || identities.canStreamAsStaff(actor)));
    }

    private FosterOrder requireParticipant(CurrentActor actor, long id) {
        if (actor.role() == AccountRole.CUSTOMER) {
            return orders.customerOrder(actor, id);
        }
        actor.requireRole(AccountRole.INSTITUTION);
        return orders.institutionOrder(actor, id);
    }

    private static Entry view(OrderMessageMapper.Message message, CurrentActor actor, FosterOrder order) {
        boolean own = (actor.role() == AccountRole.CUSTOMER) == (message.senderId() == order.customerAccountId());
        return new Entry(Long.toString(message.id()), own, message.content(),
                message.createdAt().toInstant(ZoneOffset.UTC));
    }
}
