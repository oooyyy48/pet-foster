package com.pawneighbors.foster.account.service;

import com.pawneighbors.foster.account.dto.request.CreateAdminRequest;
import com.pawneighbors.foster.account.dto.response.AccountResponse;
import com.pawneighbors.foster.account.entity.AccountEntity;
import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.account.model.AccountCredentials;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.service.AdminAuditService;
import com.pawneighbors.foster.admin.service.SiteOwnerService;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class AdminAccountCreationService {
    private final AccountMapper accounts;
    private final SiteOwnerService owners;
    private final PasswordEncoder passwords;
    private final AdminAuditService audit;
    private final ObjectMapper json;

    public AdminAccountCreationService(AccountMapper accounts, SiteOwnerService owners, PasswordEncoder passwords,
                                       AdminAuditService audit, ObjectMapper json) {
        this.accounts = accounts;
        this.owners = owners;
        this.passwords = passwords;
        this.audit = audit;
        this.json = json;
    }

    @Transactional
    public AccountResponse create(CurrentActor actor, CreateAdminRequest request) {
        owners.require(actor);
        var phone = AccountCredentials.normalizePhone(request.phone(), ErrorCode.INVALID_REQUEST);
        AccountCredentials.checkPassword(request.password(), 12, ErrorCode.INVALID_REQUEST);
        String nickname = request.nickname() == null || request.nickname().isBlank() ? null : request.nickname().strip();
        if ("oyzx".equalsIgnoreCase(nickname)) throw new BusinessException(ErrorCode.INVALID_REQUEST);
        var account = new AccountEntity();
        account.setPhone(phone);
        account.setNickname(nickname);
        account.setRole(AccountRole.ADMIN);
        account.setPasswordHash(passwords.encode(request.password()));
        try {
            accounts.insert(account);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ErrorCode.PHONE_ALREADY_REGISTERED);
        }
        audit.append(actor, "ADMIN_CREATED", "ACCOUNT", account.getId(), request.reason(),
                json.createObjectNode().put("role", "ADMIN"));
        return AccountResponse.from(account);
    }
}
