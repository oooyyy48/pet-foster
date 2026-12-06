package com.pawneighbors.foster.reporting.service;

import com.pawneighbors.foster.reporting.mapper.BookingReconciliationMapper;
import com.pawneighbors.foster.reporting.mapper.BookingReconciliationMapper.Discrepancies;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class BookingReconciliationService {
    private static final Logger LOGGER = LoggerFactory.getLogger(BookingReconciliationService.class);
    private final BookingReconciliationMapper reconciliation;

    public BookingReconciliationService(BookingReconciliationMapper reconciliation) {
        this.reconciliation = reconciliation;
    }

    public Discrepancies inspect() {
        return reconciliation.findDiscrepancies();
    }

    @Scheduled(fixedDelayString = "${foster.booking.reconciliation-delay:PT10M}",
            initialDelayString = "${foster.booking.reconciliation-delay:PT10M}")
    public void scan() {
        var result = inspect();
        if (result.capacityDays() > 0 || result.customerWallets() > 0 || result.missingPayments() > 0
                || result.missingRefunds() > 0 || result.settlementAmounts() > 0 || result.missingSettlements() > 0
                || result.overdueConfirmations() > 0 || result.retriedNotifications() > 0
                || (result.oldestQueuedNotificationSeconds() != null && result.oldestQueuedNotificationSeconds() >= 120)) {
            LOGGER.warn("Booking operations require review: {}", result);
        }
    }
}
