package com.pawneighbors.foster.institution.job;

import com.pawneighbors.foster.institution.mapper.CapacityReminderMapper;
import com.pawneighbors.foster.notification.service.NotificationOutboxService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(name = "foster.capacity.reminder-enabled", havingValue = "true", matchIfMissing = true)
public class CapacityReminderJob {
    private static final int WINDOW_DAYS = 30;
    private static final int MIN_BOOKABLE_DAYS = 7;

    private final CapacityReminderMapper reminders;
    private final NotificationOutboxService notifications;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public CapacityReminderJob(CapacityReminderMapper reminders, NotificationOutboxService notifications,
                               TransactionTemplate transactions, Clock clock) {
        this.reminders = reminders;
        this.notifications = notifications;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${foster.capacity.reminder-delay:PT24H}",
            initialDelayString = "${foster.capacity.reminder-initial-delay:PT10M}")
    public void scan() {
        for (String zone : reminders.activeTimeZones()) {
            var today = LocalDate.now(clock.withZone(ZoneId.of(zone)));
            for (var row : reminders.reminders(zone, today, today.plusDays(WINDOW_DAYS), MIN_BOOKABLE_DAYS)) {
                transactions.execute(status -> {
                    notifications.capacityWarning("service:capacity:" + row.serviceId() + ":" + today.toEpochDay() / 7,
                            row.ownerAccountId(), row.serviceId(), row.institutionName(), row.serviceName(),
                            row.bookableDays());
                    return null;
                });
            }
        }
    }
}
