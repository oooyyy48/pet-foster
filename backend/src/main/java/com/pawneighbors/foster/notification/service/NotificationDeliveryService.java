package com.pawneighbors.foster.notification.service;

import com.pawneighbors.foster.notification.mapper.NotificationOutboxMapper;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import com.pawneighbors.foster.chat.ChatEvents;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationDeliveryService {
    private final NotificationOutboxMapper outbox;

    private final ApplicationEventPublisher events;
    public NotificationDeliveryService(NotificationOutboxMapper outbox, ApplicationEventPublisher events) {
        this.events = events;
        this.outbox = outbox;
    }

    @Transactional
    public void deliver(long id) {
        var task=outbox.lockDue(id);
        if (task == null) {
            return;
        }
        outbox.deliver(id);
        outbox.markDelivered(id);
        events.publishEvent(new ChatEvents.Notice(task.accountId(),"NOTIFICATION_NEW"));
    }

    @Transactional
    public void reschedule(long id) {
        var task = outbox.lockDue(id);
        if (task != null) {
            outbox.reschedule(id, 5 << Math.min(task.attempts(), 9));
        }
    }
}
