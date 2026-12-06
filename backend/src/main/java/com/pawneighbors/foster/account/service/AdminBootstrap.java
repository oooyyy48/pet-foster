package com.pawneighbors.foster.account.service;

import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.account.model.AccountCredentials;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.admin.mapper.AdminPermissionMapper;
import com.pawneighbors.foster.admin.service.SiteOwnerService;
import com.pawneighbors.foster.admin.model.AdminPermission;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private final AdminBootstrapProperties properties;
    private final AccountMapper accounts;
    private final AdminPermissionMapper permissions;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transaction;
    private final SiteOwnerService owners;

    public AdminBootstrap(AdminBootstrapProperties properties, AccountMapper accounts,
                          AdminPermissionMapper permissions, PasswordEncoder passwords, TransactionTemplate transaction,
                          SiteOwnerService owners) {
        this.properties = properties;
        this.accounts = accounts;
        this.permissions = permissions;
        this.passwords = passwords;
        this.transaction = transaction;
        this.owners = owners;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (properties.adminPhone().isBlank() && properties.adminPassword().isEmpty()
                && !properties.grantAssistantMessageRead() && !properties.siteOwner()) {
            return;
        }
        String phone = AccountCredentials.phoneIfValid(properties.adminPhone());
        if (phone == null) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PHONE must be a valid mainland China mobile number");
        }
        String password = properties.adminPassword();
        validatePassword(password, 1, "BOOTSTRAP_ADMIN_PASSWORD must be non-blank and at most 72 UTF-8 bytes");
        transaction.executeWithoutResult(status -> {
            boolean created = !accounts.existsForBootstrap(phone);
            if (created) {
                validatePassword(password, 12, "BOOTSTRAP_ADMIN_PASSWORD must be at least 12 characters when creating an administrator");
                accounts.insertBootstrapAdmin(phone, passwords.encode(password));
            }
            var admin = accounts.lockBootstrapAdmin(phone);
            if (admin == null || admin.getRole() != AccountRole.ADMIN || admin.getStatus() != AccountStatus.ACTIVE
                    || !passwords.matches(password, admin.getPasswordHash())) {
                throw new IllegalStateException("BOOTSTRAP_ADMIN_PHONE and BOOTSTRAP_ADMIN_PASSWORD must match an active administrator");
            }
            if (properties.siteOwner()) {
                owners.bind(admin.getId());
                accounts.assignSiteOwnerNickname(admin.getId());
            }
            if (properties.grantAssistantMessageRead()) {
                permissions.grant(admin.getId(), AdminPermission.ASSISTANT_MESSAGE_READ);
            }
            if (created) {
                for (var permission : AdminPermission.values()) {
                    if (permission != AdminPermission.ASSISTANT_MESSAGE_READ) permissions.grant(admin.getId(), permission);
                }
            }
        });
    }

    private static void validatePassword(String password, int minimumLength, String message) {
        try {
            AccountCredentials.checkPassword(password, minimumLength, ErrorCode.INVALID_REQUEST);
        } catch (BusinessException exception) {
            throw new IllegalStateException(message);
        }
    }
}
