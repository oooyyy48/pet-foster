package com.pawneighbors.foster.finance.service;

import com.pawneighbors.foster.admin.service.AdminAuditService;
import com.pawneighbors.foster.admin.service.SiteOwnerService;
import com.pawneighbors.foster.booking.entity.FosterOrder;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.finance.dto.FinanceRequests.PublishRule;
import com.pawneighbors.foster.finance.mapper.CommissionMapper;
import com.pawneighbors.foster.finance.mapper.InstitutionFinanceMapper;
import com.pawneighbors.foster.finance.model.CommissionRule;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class SettlementService {
    private final CommissionMapper rules;
    private final InstitutionFinanceMapper finance;
    private final WalletService wallets;
    private final SiteOwnerService owners;
    private final AdminAuditService audit;
    private final ObjectMapper json;

    public SettlementService(CommissionMapper rules, InstitutionFinanceMapper finance, WalletService wallets,
                             SiteOwnerService owners, AdminAuditService audit, ObjectMapper json) {
        this.rules = rules;
        this.finance = finance;
        this.wallets = wallets;
        this.owners = owners;
        this.audit = audit;
        this.json = json;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void snapshot(long orderId) {
        rules.snapshot(orderId, rules.current().version());
    }

    // The booking transaction holds the order row until both settlement and its terminal status commit.
    @Transactional(propagation = Propagation.MANDATORY)
    public void settle(FosterOrder order, BigDecimal refunded) {
        if (finance.settled(order.id()) != null) return;
        var payment = wallets.findPayment(order.id());
        if (payment == null) throw new IllegalStateException("Paid order is missing its wallet ledger entry");
        var rule = rules.find(rules.versionForOrder(order.id()));
        var net = payment.amount().subtract(refunded);
        var commission = rule.commission(net);
        var income = net.subtract(commission);

        long institution = order.institutionId();
        finance.ensureWallet(institution);
        var wallet = finance.lockWallet(institution);
        finance.insertSettlement(order.id(), institution, rule.version(), payment.amount(), refunded, commission, income);
        var available = wallet.availableBalance().add(income);
        finance.updateWallet(institution, available, wallet.frozenBalance());
        finance.post(institution, "ORDER_SETTLEMENT", finance.settled(order.id()), null, income, available, wallet.frozenBalance());
    }

    public CommissionRule current(CurrentActor actor) {
        owners.require(actor);
        return rules.current();
    }

    @Transactional
    public CommissionRule publish(CurrentActor actor, PublishRule request) {
        owners.require(actor);
        if (!rate(request.firstRate()) || !rate(request.secondRate()) || !rate(request.thirdRate())
                || request.firstRate().compareTo(request.secondRate()) < 0 || request.secondRate().compareTo(request.thirdRate()) < 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        rules.lockPublication();
        var previous = rules.currentForPublication();
        if (previous.version() != request.version()) throw new BusinessException(ErrorCode.SETTING_VERSION_CONFLICT);
        int version = previous.version() + 1;
        rules.publish(version, request.firstRate(), request.secondRate(), request.thirdRate(), actor.id());
        var published = rules.find(version);
        var change = json.createObjectNode();
        change.set("before", json.valueToTree(previous));
        change.set("after", json.valueToTree(published));
        audit.append(actor, "COMMISSION_RULE_PUBLISHED", "COMMISSION_RULE", version, request.reason(), change);
        return published;
    }

    private boolean rate(BigDecimal value) {
        return value.signum() >= 0 && value.compareTo(BigDecimal.ONE) <= 0 && value.stripTrailingZeros().scale() <= 4;
    }
}
