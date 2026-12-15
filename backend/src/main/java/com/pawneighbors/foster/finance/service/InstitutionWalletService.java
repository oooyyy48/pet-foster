package com.pawneighbors.foster.finance.service;

import org.springframework.security.access.prepost.PreAuthorize;
import static com.pawneighbors.foster.finance.dto.FinanceResponses.id;
import static com.pawneighbors.foster.finance.dto.FinanceResponses.time;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.admin.service.AdminAuditService;
import com.pawneighbors.foster.admin.service.SiteOwnerService;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.finance.dto.FinanceRequests.Review;
import com.pawneighbors.foster.finance.dto.FinanceRequests.Withdraw;
import com.pawneighbors.foster.finance.dto.FinanceResponses;
import com.pawneighbors.foster.finance.mapper.InstitutionFinanceMapper;
import com.pawneighbors.foster.finance.model.FinancePeriod;
import com.pawneighbors.foster.finance.model.Money;
import com.pawneighbors.foster.institution.model.InstitutionStatus;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class InstitutionWalletService {
    private static final int PAGE_SIZE = 6;
    private final InstitutionAccess institutions;
    private final InstitutionFinanceMapper finance;
    private final SiteOwnerService owners;
    private final AdminAuditService audit;
    private final ObjectMapper json;
    private final ZoneId platformZone;

    public InstitutionWalletService(InstitutionAccess institutions, InstitutionFinanceMapper finance, SiteOwnerService owners,
                                    AdminAuditService audit, ObjectMapper json,
                                    @Value("${foster.platform-time-zone}") String platformZone) {
        this.institutions = institutions;
        this.finance = finance;
        this.owners = owners;
        this.audit = audit;
        this.json = json;
        this.platformZone = ZoneId.of(platformZone);
    }

    public FinanceResponses.Balance balance(CurrentActor actor) {
        var institution = institutions.getOwned(actor);
        var wallet = finance.wallet(institution.id());
        return new FinanceResponses.Balance(wallet == null ? "0.00" : amount(wallet.availableBalance()),
                wallet == null ? "0.00" : amount(wallet.frozenBalance()), "CNY", institution.timeZone());
    }

    public PageResult<FinanceResponses.Entry> ledger(CurrentActor actor, long page, LocalDate from, LocalDate to, String orderNo) {
        var institution = institutions.getOwned(actor);
        return entries(finance.ledger(new Page<>(page, PAGE_SIZE), institution.id(),
                FinancePeriod.of(from, to, ZoneId.of(institution.timeZone())), orderNo == null ? "" : orderNo.strip()));
    }

    public PageResult<FinanceResponses.Withdrawal> withdrawals(CurrentActor actor, long page, LocalDate from, LocalDate to) {
        var institution = institutions.getOwned(actor);
        return withdrawals(finance.withdrawals(new Page<>(page, PAGE_SIZE), institution.id(), null,
                FinancePeriod.of(from, to, ZoneId.of(institution.timeZone()))));
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    public FinanceResponses.Withdrawal withdraw(CurrentActor actor, Withdraw request) {
        var institution = institutions.lockOwned(actor);
        if (institution.status() != InstitutionStatus.APPROVED) throw new BusinessException(ErrorCode.FORBIDDEN);
        var amount = Money.positive(request.amount());
        long institutionId = institution.id();
        finance.ensureWallet(institutionId);
        var wallet = finance.lockWallet(institutionId);
        var previous = finance.findRequest(institutionId, request.requestId());
        if (previous != null) {
            if (previous.amount().compareTo(amount) != 0) throw new BusinessException(ErrorCode.REQUEST_CONFLICT);
            return withdrawal(previous);
        }
        var available = wallet.availableBalance().subtract(amount);
        if (available.signum() < 0) throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE);
        var frozen = wallet.frozenBalance().add(amount);
        finance.insertWithdrawal(institutionId, request.requestId(), amount);
        var result = finance.findRequest(institutionId, request.requestId());
        finance.updateWallet(institutionId, available, frozen);
        finance.post(institutionId, "WITHDRAWAL_REQUESTED", null, result.id(), amount, available, frozen);
        return withdrawal(result);
    }

    @Retryable(includes = PessimisticLockingFailureException.class, maxRetries = 2, delay = 30, jitter = 15)
    @Transactional
    @PreAuthorize("@adminPermissionService.canOperate(#actor, 'WITHDRAWAL_REVIEW')")
    public FinanceResponses.Withdrawal review(CurrentActor actor, long id, Review request) {
        owners.require(actor);
        var candidate = finance.withdrawal(id);
        if (candidate == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        var wallet = finance.lockWallet(candidate.institutionId());
        var withdrawal = finance.lockWithdrawal(id);
        var decision = request.decision().name();
        var note = request.note().strip();
        if (!"PENDING".equals(withdrawal.status())) {
            if (!decision.equals(withdrawal.status()) || !note.equals(withdrawal.reviewNote())) {
                throw new BusinessException(ErrorCode.REQUEST_CONFLICT);
            }
            return withdrawal(withdrawal);
        }
        var amount = withdrawal.amount();
        var available = "REJECTED".equals(decision) ? wallet.availableBalance().add(amount) : wallet.availableBalance();
        var frozen = wallet.frozenBalance().subtract(amount);
        if (finance.review(id, decision, actor.id(), note) != 1) throw new BusinessException(ErrorCode.STATE_CONFLICT);
        finance.updateWallet(withdrawal.institutionId(), available, frozen);
        finance.post(withdrawal.institutionId(), "WITHDRAWAL_" + decision, null, id, amount, available, frozen);
        audit.append(actor, "WITHDRAWAL_" + decision, "INSTITUTION_WITHDRAWAL", id, note,
                json.createObjectNode().put("amount", amount.toPlainString()).put("institutionId", withdrawal.institutionId()));
        return withdrawal(finance.lockWithdrawal(id));
    }

    public PageResult<FinanceResponses.Withdrawal> reviewQueue(CurrentActor actor, long page, Long institution,
                                                                 String status, LocalDate from, LocalDate to) {
        owners.require(actor);
        return withdrawals(finance.withdrawals(new Page<>(page, PAGE_SIZE), institution, status,
                FinancePeriod.of(from, to, platformZone)));
    }

    public FinanceResponses.Revenue revenue(CurrentActor actor, Long institution, LocalDate from, LocalDate to) {
        owners.require(actor);
        var result = finance.revenue(institution, FinancePeriod.of(from, to, platformZone));
        return new FinanceResponses.Revenue(amount(result.commissionAmount()), amount(result.institutionAmount()),
                result.settlements(), platformZone.getId());
    }

    public PageResult<FinanceResponses.Entry> commissions(CurrentActor actor, long page, Long institution, LocalDate from, LocalDate to) {
        owners.require(actor);
        return entries(finance.commissions(new Page<>(page, PAGE_SIZE), institution, FinancePeriod.of(from, to, platformZone)));
    }

    public List<FinanceResponses.Institution> institutionOptions(CurrentActor actor) {
        owners.require(actor);
        return finance.institutions().stream().map(row -> new FinanceResponses.Institution(id(row.id()), row.name())).toList();
    }

    private PageResult<FinanceResponses.Entry> entries(IPage<InstitutionFinanceMapper.Entry> page) {
        var items = page.getRecords().stream().map(row -> new FinanceResponses.Entry(id(row.id()), row.businessType(),
                switch (row.businessType()) {
                    case "WITHDRAWAL_REQUESTED" -> "DEBIT";
                    case "WITHDRAWAL_APPROVED" -> "OUT";
                    case "WITHDRAWAL_REJECTED", "ORDER_SETTLEMENT", "PLATFORM_COMMISSION" -> "CREDIT";
                    default -> throw new IllegalStateException("Unexpected wallet event");
                },
                amount(row.amount()), amount(row.availableAfter()), amount(row.frozenAfter()), id(row.institutionId()),
                row.institutionName(), id(row.orderId()), row.orderNo(), row.status(), time(row.createdAt()), id(row.withdrawalId()),
                amount(row.paidAmount()), amount(row.refundedAmount()), amount(row.commissionAmount()),
                amount(row.institutionAmount()), row.ruleVersion(), row.reviewNote())).toList();
        return new PageResult<>(items, page.getTotal(), page.getCurrent(), PAGE_SIZE);
    }

    private PageResult<FinanceResponses.Withdrawal> withdrawals(IPage<InstitutionFinanceMapper.Withdrawal> page) {
        return new PageResult<>(page.getRecords().stream().map(this::withdrawal).toList(), page.getTotal(),
                page.getCurrent(), PAGE_SIZE);
    }

    private FinanceResponses.Withdrawal withdrawal(InstitutionFinanceMapper.Withdrawal row) {
        return new FinanceResponses.Withdrawal(id(row.id()), id(row.institutionId()), row.institutionName(), amount(row.amount()),
                row.status(), time(row.createdAt()), time(row.reviewedAt()), row.reviewNote());
    }

    private String amount(BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }
}
