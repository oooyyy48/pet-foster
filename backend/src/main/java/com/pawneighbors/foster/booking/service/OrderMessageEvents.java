package com.pawneighbors.foster.booking.service;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
public class OrderMessageEvents {
    public record Changed(long orderId) {
    }

    private final ConcurrentHashMap<Long, Set<SseEmitter>> listeners = new ConcurrentHashMap<>();

    public SseEmitter subscribe(long orderId) {
        var emitter = new SseEmitter(55_000L);
        Runnable remove = () -> listeners.computeIfPresent(orderId, (id, group) -> {
            group.remove(emitter);
            return group.isEmpty() ? null : group;
        });
        emitter.onCompletion(remove);
        emitter.onTimeout(() -> {
            remove.run();
            emitter.complete();
        });
        emitter.onError(error -> remove.run());
        listeners.compute(orderId, (id, group) -> {
            var entries = group == null ? ConcurrentHashMap.<SseEmitter>newKeySet() : group;
            entries.add(emitter);
            return entries;
        });
        signal(emitter, "ready");
        return emitter;
    }

    @TransactionalEventListener
    public void messageCommitted(Changed event) {
        var group = listeners.get(event.orderId());
        if (group != null) group.forEach(emitter -> signal(emitter, "message"));
    }

    private static void signal(SseEmitter emitter, String event) {
        try {
            emitter.send(SseEmitter.event().name(event).data("refresh"));
        } catch (IOException | IllegalStateException failure) {
            emitter.complete();
        }
    }
}
