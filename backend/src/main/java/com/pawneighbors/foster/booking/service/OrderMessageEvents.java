package com.pawneighbors.foster.booking.service;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
public class OrderMessageEvents {
    public record Changed(long orderId) {
    }

    private record Listener(SseEmitter emitter, BooleanSupplier authorized) {}

    private final ConcurrentHashMap<Long, Set<Listener>> listeners = new ConcurrentHashMap<>();

    public SseEmitter subscribe(long orderId, BooleanSupplier authorized) {
        var emitter = new SseEmitter(55_000L);
        var listener = new Listener(emitter, authorized);
        Runnable remove = () -> listeners.computeIfPresent(orderId, (id, group) -> {
            group.remove(listener);
            return group.isEmpty() ? null : group;
        });
        emitter.onCompletion(remove);
        emitter.onTimeout(() -> {
            remove.run();
            emitter.complete();
        });
        emitter.onError(error -> remove.run());
        listeners.compute(orderId, (id, group) -> {
            var entries = group == null ? ConcurrentHashMap.<Listener>newKeySet() : group;
            entries.add(listener);
            return entries;
        });
        signalIfAuthorized(listener, "ready");
        return emitter;
    }

    @TransactionalEventListener
    public void messageCommitted(Changed event) {
        var group = listeners.get(event.orderId());
        if (group != null) group.forEach(listener -> signalIfAuthorized(listener, "message"));
    }

    private static void signalIfAuthorized(Listener listener, String event) {
        var emitter = listener.emitter();
        try {
            if (listener.authorized().getAsBoolean()) {
                emitter.send(SseEmitter.event().name(event).data("refresh"));
            } else {
                emitter.complete();
            }
        } catch (IOException | IllegalStateException failure) {
            emitter.complete();
        } catch (RuntimeException failure) {
            // A failed authorization check must not send a signal to a stale connection.
            emitter.completeWithError(failure);
        }
    }
}
