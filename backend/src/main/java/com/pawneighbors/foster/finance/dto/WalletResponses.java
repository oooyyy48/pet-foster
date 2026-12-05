package com.pawneighbors.foster.finance.dto;

import com.pawneighbors.foster.finance.entity.WalletLedgerEntry;
import com.pawneighbors.foster.finance.model.LedgerType;
import com.pawneighbors.foster.finance.model.TopupMethod;
import java.time.Instant;
import java.time.ZoneOffset;

public final class WalletResponses {
    private WalletResponses() {
    }

    public record Balance(String balance, String currency, boolean demoTopupEnabled, String demoTopupMaxAmount,
                          String timeZone) {
    }

    public record Entry(String id, LedgerType businessType, String businessNo, String direction, String amount,
                        String balanceAfter, String orderId, String refundRequestId, Instant createdAt,
                        TopupMethod topupMethod, String institutionId, String institutionName, String orderNo, String status) {
        public static Entry from(WalletLedgerEntry entry) {
            return new Entry(Long.toString(entry.id()), entry.businessType(), entry.businessNo(), entry.direction(),
                    entry.amount().toPlainString(), entry.balanceAfter().toPlainString(),
                    entry.orderId() == null ? null : entry.orderId().toString(),
                    entry.refundRequestId() == null ? null : entry.refundRequestId().toString(),
                    entry.createdAt().toInstant(ZoneOffset.UTC), entry.topupMethod(), FinanceResponses.id(entry.institutionId()),
                    entry.institutionName(), entry.orderNo(), "COMPLETED");
        }
    }
}
