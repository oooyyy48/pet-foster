package com.pawneighbors.foster.admin.service;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.mapper.AdminPermissionMapper;
import com.pawneighbors.foster.admin.model.AdminPermission;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;

@Service
public class AdminPermissionService {
    private final AdminPermissionMapper permissions;

    public AdminPermissionService(AdminPermissionMapper permissions) {
        this.permissions = permissions;
    }

    public void require(CurrentActor actor, AdminPermission permission) {
        actor.requireRole(AccountRole.ADMIN);
        if (!permissions.exists(actor.id(), permission)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }
}
