package com.pawneighbors.foster.notification.job;

import com.pawneighbors.foster.notification.mapper.NotificationOutboxMapper;
import com.pawneighbors.foster.notification.service.NotificationDeliveryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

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
    }
}
