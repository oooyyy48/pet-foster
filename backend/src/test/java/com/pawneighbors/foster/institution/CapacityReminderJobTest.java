package com.pawneighbors.foster.institution;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pawneighbors.foster.institution.job.CapacityReminderJob;
import com.pawneighbors.foster.institution.mapper.CapacityReminderMapper;
import com.pawneighbors.foster.notification.service.NotificationOutboxService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

class CapacityReminderJobTest {
    private final CapacityReminderMapper reminders = mock(CapacityReminderMapper.class);
    private final NotificationOutboxService notifications = mock(NotificationOutboxService.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), ZoneOffset.UTC);
    private final CapacityReminderJob job = new CapacityReminderJob(reminders, notifications, transactions, clock);

    @BeforeEach
    void setUp() {
        doAnswer(invocation -> ((TransactionCallback<?>) invocation.getArgument(0)).doInTransaction(null))
                .when(transactions).execute(any(TransactionCallback.class));
    }

    @Test
    void notifiesInstitutionWhenCoverageIsLow() {
        var today = LocalDate.of(2026, 6, 1);
        when(reminders.activeTimeZones()).thenReturn(List.of("Asia/Shanghai"));
        when(reminders.reminders(eq("Asia/Shanghai"), eq(today), eq(today.plusDays(30)), eq(7)))
                .thenReturn(List.of(new CapacityReminderMapper.ReminderRow(9, "猫咪寄养", 5, "爪邻", 3)));

        job.scan();

        verify(notifications).capacityWarning(argThat(key -> key.startsWith("service:capacity:9:")),
                eq(5L), eq(9L), eq("爪邻"), eq("猫咪寄养"), eq(3));
    }

    @Test
    void skipsWhenEveryPackageHasEnoughDates() {
        when(reminders.activeTimeZones()).thenReturn(List.of("Asia/Shanghai"));
        when(reminders.reminders(any(), any(), any(), eq(7))).thenReturn(List.of());

        job.scan();

        verifyNoInteractions(notifications);
    }
}
