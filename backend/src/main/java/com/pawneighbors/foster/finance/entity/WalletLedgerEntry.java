package com.pawneighbors.foster.finance.entity;

import com.pawneighbors.foster.finance.model.LedgerType;
import com.pawneighbors.foster.finance.model.TopupMethod;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record WalletLedgerEntry(long id, long walletAccountId, LedgerType businessType, String businessNo, String direction,
                                BigDecimal amount, BigDecimal balanceAfter, Long orderId, Long refundRequestId,
                                LocalDateTime createdAt, TopupMethod topupMethod, Long institutionId,
                                String institutionName, String orderNo) {
}
