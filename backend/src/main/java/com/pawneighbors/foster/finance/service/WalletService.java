package com.pawneighbors.foster.finance.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.model.PlatformSettingKey;
import com.pawneighbors.foster.admin.service.PlatformSettingService;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.finance.dto.DemoTopupRequest;
import com.pawneighbors.foster.finance.dto.WalletResponses;
import com.pawneighbors.foster.finance.entity.WalletLedgerEntry;
import com.pawneighbors.foster.finance.mapper.WalletAccountMapper;
import com.pawneighbors.foster.finance.mapper.WalletAccountMapper.WalletRow;
import com.pawneighbors.foster.finance.mapper.WalletLedgerMapper;
import com.pawneighbors.foster.finance.model.LedgerType;
import com.pawneighbors.foster.finance.model.Money;
import com.pawneighbors.foster.finance.model.TopupMethod;
import com.pawneighbors.foster.finance.model.FinancePeriod;
import com.pawneighbors.foster.finance.dto.FinanceResponses;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletService {
    private final WalletAccountMapper wallets;
    private final WalletLedgerMapper ledger;
    private final PlatformSettingService settings;
    private final boolean demoEnabled;
    private final ZoneId platformZone;

    public WalletService(WalletAccountMapper wallets, WalletLedgerMapper ledger, PlatformSettingService settings,
                         @Value("${foster.demo-topup-enabled}") boolean demoEnabled,
                         @Value("${foster.platform-time-zone}") String platformZone) {
        this.wallets = wallets;
        this.ledger = ledger;
        this.settings = settings;
        this.demoEnabled = demoEnabled;
        this.platformZone = ZoneId.of(platformZone);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void createForCustomer(long accountId) {
        wallets.insertForCustomer(accountId);
    }

    public WalletResponses.Balance balance(CurrentActor actor) {
        actor.requireRole(AccountRole.CUSTOMER);
        var limit = settings.get(PlatformSettingKey.DEMO_TOPUP_MAX_AMOUNT).decimalValue();
        return new WalletResponses.Balance(requireWallet(wallets.find(actor.id())).balance().toPlainString(),
                "CNY", demoEnabled, limit.setScale(2).toPlainString(), platformZone.getId());
    }

    @Transactional(readOnly = true)
    public PageResult<WalletResponses.Entry> ledger(CurrentActor actor, long page, long size,
                                                     LocalDate from, LocalDate to, Long institution) {
        actor.requireRole(AccountRole.CUSTOMER);
        var result = ledger.list(new Page<>(page, size), requireWallet(wallets.find(actor.id())).id(),
                FinancePeriod.of(from, to, platformZone), institution);
        return new PageResult<>(result.getRecords().stream().map(WalletResponses.Entry::from).toList(),
                result.getTotal(), page, size);
    }

    public List<FinanceResponses.Institution> institutions(CurrentActor actor) {
        actor.requireRole(AccountRole.CUSTOMER);
        return ledger.institutions(requireWallet(wallets.find(actor.id())).id()).stream()
                .map(row -> new FinanceResponses.Institution(Long.toString(row.id()), row.name())).toList();
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public WalletResponses.Entry topup(CurrentActor actor, DemoTopupRequest request) {
        actor.requireRole(AccountRole.CUSTOMER);
        if (!demoEnabled) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        BigDecimal amount = Money.positive(request.amount());
        var wallet = requireWallet(wallets.lock(actor.id()));
        var previous = ledger.findByBusiness(LedgerType.DEMO_TOPUP, request.requestId());
        if (previous != null) {
            if (previous.walletAccountId() != wallet.id() || previous.amount().compareTo(amount) != 0
                    || !Objects.equals(previous.topupMethod(), request.method())) {
                throw new BusinessException(ErrorCode.REQUEST_CONFLICT);
            }
            return WalletResponses.Entry.from(previous);
        }
        var limit = settings.get(PlatformSettingKey.DEMO_TOPUP_MAX_AMOUNT);
        if (!limit.isNumber() || amount.compareTo(limit.decimalValue()) > 0) {
            throw new BusinessException(ErrorCode.AMOUNT_OUT_OF_RANGE);
        }
        try {
            post(wallet, LedgerType.DEMO_TOPUP, request.requestId(), amount, null, null, true, request.method());
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ErrorCode.REQUEST_CONFLICT);
        }
        return WalletResponses.Entry.from(ledger.findByBusiness(LedgerType.DEMO_TOPUP, request.requestId()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public WalletRow lockForPosting(long accountId) {
        return requireWallet(wallets.lock(accountId));
    }

    public WalletLedgerEntry findPayment(long orderId) {
        return ledger.findPayment(orderId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void debitOrder(WalletRow wallet, long orderId, String orderNo, BigDecimal amount) {
        post(wallet, LedgerType.ORDER_PAYMENT, orderNo, amount, orderId, null, false, null);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void creditRefund(long accountId, long orderId, long refundId, String refundNo, BigDecimal amount) {
        post(requireWallet(wallets.lock(accountId)), LedgerType.ORDER_REFUND, refundNo, amount, orderId, refundId, true, null);
    }

    private void post(WalletRow wallet, LedgerType type, String number, BigDecimal amount,
                      Long orderId, Long refundId, boolean credit, TopupMethod method) {
        BigDecimal after = credit ? wallet.balance().add(amount) : wallet.balance().subtract(amount);
        if (after.signum() < 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE);
        }
        if (after.compareTo(Money.MAX) > 0) {
            throw new BusinessException(ErrorCode.AMOUNT_OUT_OF_RANGE);
        }
        ledger.insert(wallet.id(), type, number, credit ? "CREDIT" : "DEBIT", amount, after, orderId, refundId, method);
        wallets.updateBalance(wallet.id(), after);
    }

    private WalletRow requireWallet(WalletRow wallet) {
        if (wallet == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return wallet;
    }
}
