package com.pawneighbors.foster.admin.service;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.mapper.AdminAuditLogMapper;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
public class AdminAuditService {
    private final AdminAuditLogMapper audit;

    public AdminAuditService(AdminAuditLogMapper audit) {
        this.audit = audit;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void append(CurrentActor actor, String action, String resourceType, long resourceId,
                       String reason, JsonNode changeSummary) {
        actor.requireRole(AccountRole.ADMIN);
        audit.append(actor.id(), action, resourceType, resourceId, reason,
                changeSummary == null ? null : changeSummary.toString());
    }
}
