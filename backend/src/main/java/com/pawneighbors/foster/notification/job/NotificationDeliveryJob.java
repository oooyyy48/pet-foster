package com.pawneighbors.foster.notification.job;

import com.pawneighbors.foster.notification.mapper.NotificationOutboxMapper;
import com.pawneighbors.foster.notification.service.NotificationDeliveryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.beans.factory.annotation.Value;
import com.pawneighbors.foster.notification.service.NotificationOutboxService;

@Component
@ConditionalOnProperty(name = "foster.notification.delivery-enabled", havingValue = "true", matchIfMissing = true)
public class NotificationDeliveryJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(NotificationDeliveryJob.class);
    private final NotificationOutboxMapper outbox;
    private final NotificationDeliveryService delivery;

    public NotificationDeliveryJob(NotificationOutboxMapper outbox, NotificationDeliveryService delivery) {
        this.outbox = outbox;
        this.delivery = delivery;
    }

    @Value("${foster.notification.immediate:true}") private boolean immediate;

    // Collapse bursts of committed events into one scan, including arrivals during a scan.
    private final AtomicBoolean scanning = new AtomicBoolean();
    private final AtomicBoolean pending = new AtomicBoolean();

    @TransactionalEventListener
    public void queued(NotificationOutboxService.Queued event) {
        if (!immediate) return;
        pending.set(true);
        if (!scanning.compareAndSet(false, true)) return;
        CompletableFuture.runAsync(() -> {
            try {
                while (pending.getAndSet(false)) scan();
            } catch (RuntimeException failure) {
                LOGGER.warn("Immediate delivery failed ({})", failure.getClass().getSimpleName());
            } finally {
                scanning.set(false);
                if (pending.get()) queued(event);
            }
        });
    }

    @Scheduled(fixedDelayString = "${foster.notification.delivery-delay:PT5S}",
            initialDelayString = "${foster.notification.delivery-delay:PT5S}")
    public void scan() {
        for (long id : outbox.due()) {
            try {
                delivery.deliver(id);
            } catch (RuntimeException failure) {
                LOGGER.warn("Notification delivery failed for {} ({})", id, failure.getClass().getSimpleName());
                try {
                    delivery.reschedule(id);
                } catch (RuntimeException retryFailure) {
                    LOGGER.warn("Notification retry scheduling failed for {} ({})", id, retryFailure.getClass().getSimpleName());
                }
            }
        }
    }

    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    public void remindOrderDeadlines() {
        outbox.remindUpcomingOrderDeadlines();
        outbox.staffDeadlines();
        scan();
    }
}
