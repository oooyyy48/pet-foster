package com.pawneighbors.foster.booking.job;

import com.pawneighbors.foster.booking.service.OrderCommandService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "foster.booking.timeout-job-enabled", havingValue = "true", matchIfMissing = true)
public class OrderPaymentTimeoutJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(OrderPaymentTimeoutJob.class);
    private final OrderCommandService orders;

    public OrderPaymentTimeoutJob(OrderCommandService orders) {
        this.orders = orders;
    }

    @Scheduled(fixedDelayString = "${foster.booking.timeout-scan-delay:PT30S}")
    public void scan() {
        for (long id : orders.expiredConfirmationCandidates()) {
            try {
                orders.expireConfirmation(id);
            } catch (RuntimeException exception) {
                LOGGER.error("Confirmation timeout processing failed for order {} ({})", id, exception.getClass().getSimpleName());
            }
        }
        for (long id : orders.expiredCandidates()) {
            try {
                orders.expire(id);
            } catch (RuntimeException exception) {
                LOGGER.error("Payment timeout processing failed for order {} ({})", id, exception.getClass().getSimpleName());
            }
        }
    }
}
