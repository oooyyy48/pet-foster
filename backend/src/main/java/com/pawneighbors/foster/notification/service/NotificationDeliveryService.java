package com.pawneighbors.foster.notification.service;

import com.pawneighbors.foster.notification.mapper.NotificationOutboxMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationDeliveryService {
    private final NotificationOutboxMapper outbox;

    public NotificationDeliveryService(NotificationOutboxMapper outbox) {
        this.outbox = outbox;
    }

    @Transactional
    public void deliver(long id) {
        if (outbox.lockDue(id) == null) {
            return;
        }
        outbox.deliver(id);
        outbox.markDelivered(id);
    }

    @Transactional
    public void reschedule(long id) {
        var task = outbox.lockDue(id);
        if (task != null) {
            outbox.reschedule(id, 5 << Math.min(task.attempts(), 9));
        }
    }
}
