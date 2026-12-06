package com.pawneighbors.foster.admin.service;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.admin.mapper.AdminPermissionMapper;
import com.pawneighbors.foster.admin.model.AdminPermission;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class AdminPermissionService {
    private final AdminPermissionMapper permissions;
    private final SiteOwnerService owners;
    private final AccountMapper accounts;
    private final AdminAuditService audit;
    private final ObjectMapper json;

    public AdminPermissionService(AdminPermissionMapper permissions, SiteOwnerService owners, AccountMapper accounts,
                                  AdminAuditService audit, ObjectMapper json) {
        this.permissions = permissions;
        this.owners = owners;
        this.accounts = accounts;
        this.audit = audit;
        this.json = json;
    }

    public void require(CurrentActor actor, AdminPermission permission) {
        actor.requireRole(AccountRole.ADMIN);
        if (!permissions.exists(actor.id(), permission)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }

    public boolean canOperate(CurrentActor actor, String code) {
        return actor != null && actor.role() == AccountRole.ADMIN
                && (owners.isOwner(actor.id()) || permissions.exists(actor.id(), AdminPermission.valueOf(code)));
    }

    @Transactional
    public void setOperation(CurrentActor actor, long id, AdminPermission permission, boolean enabled, String reason) {
        owners.require(actor);
        var account = accounts.lockById(id);
        if (account == null || account.getRole() != AccountRole.ADMIN) throw new BusinessException(ErrorCode.NOT_FOUND);
        if (permission == AdminPermission.ASSISTANT_MESSAGE_READ || owners.isOwner(id)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        if (enabled) permissions.grant(id, permission);
        else permissions.revoke(id, permission);
        audit.append(actor, "ADMIN_OPERATION_PERMISSION_CHANGED", "ACCOUNT", id, reason,
                json.createObjectNode().put("permission", permission.name()).put("enabled", enabled));
    }
}
