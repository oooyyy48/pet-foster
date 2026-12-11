package com.pawneighbors.foster.account.service;

import com.pawneighbors.foster.account.dto.request.UpdateAccountStatusRequest;
import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.admin.service.AdminAuditService;
import com.pawneighbors.foster.admin.service.SiteOwnerService;
import com.pawneighbors.foster.booking.mapper.OrderMapper;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class AccountStatusService {
    private final AccountMapper accounts;
    private final AdminAuditService audit;
    private final ObjectMapper json;
    private final SiteOwnerService owners;
    private final OrderMapper orders;

    public AccountStatusService(AccountMapper accounts, AdminAuditService audit, ObjectMapper json, SiteOwnerService owners,
                                OrderMapper orders) {
        this.accounts = accounts;
        this.audit = audit;
        this.json = json;
        this.owners = owners;
        this.orders = orders;
    }

    @Transactional
    public AccountStatus update(CurrentActor actor, long accountId, UpdateAccountStatusRequest request) {
        actor.requireRole(AccountRole.ADMIN);
        var target = accounts.lockById(accountId);
        if (target == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (target.getRole() == AccountRole.ADMIN && (!owners.isOwner(actor.id()) || owners.isOwner(accountId))) {
            throw new BusinessException(ErrorCode.ACCOUNT_STATUS_CONFLICT);
        }
        if (target.getStatus() != request.status()) {
            if (request.status() == AccountStatus.DISABLED && target.getRole() == AccountRole.INSTITUTION
                    && target.getStaffInstitutionId() == null
                    && orders.hasPaidOrdersRequiringCare(accountId)) {
                throw new BusinessException(ErrorCode.INSTITUTION_HAS_ACTIVE_STAYS);
            }
            accounts.updateStatus(accountId, request.status());
            if (request.status() == AccountStatus.DISABLED && target.getRole() == AccountRole.INSTITUTION
                    && target.getStaffInstitutionId() == null) {
                accounts.revokeInstitutionStaffSessions(accountId);
            }
            var change = json.createObjectNode().put("before", target.getStatus().name())
                    .put("after", request.status().name());
            audit.append(actor, "ACCOUNT_STATUS_CHANGED", "ACCOUNT", accountId, request.reason(), change);
        }
        return request.status();
    }
}
