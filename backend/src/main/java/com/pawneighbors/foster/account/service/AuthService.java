package com.pawneighbors.foster.account.service;

import com.pawneighbors.foster.account.dto.request.LoginRequest;
import com.pawneighbors.foster.account.dto.request.RegisterRequest;
import com.pawneighbors.foster.account.dto.response.AccountResponse;
import com.pawneighbors.foster.account.dto.response.LoginResponse;
import com.pawneighbors.foster.account.entity.AccountEntity;
import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.account.model.AccountCredentials;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.finance.service.WalletService;
import com.pawneighbors.foster.admin.service.SiteOwnerService;
import com.pawneighbors.foster.security.jwt.JwtTokenService;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final AccountMapper accounts;
    private final WalletService wallets;
    private final PasswordEncoder passwords;
    private final JwtTokenService tokens;
    private final Clock clock;
    private final String dummyHash;
    private final SiteOwnerService owners;

    public AuthService(AccountMapper accounts, WalletService wallets, PasswordEncoder passwords,
                       JwtTokenService tokens, Clock clock, SiteOwnerService owners) {
        this.accounts = accounts;
        this.wallets = wallets;
        this.passwords = passwords;
        this.tokens = tokens;
        this.clock = clock;
        this.owners = owners;
        this.dummyHash = passwords.encode("dummy-login-verification");
    }

    @Transactional
    public AccountResponse register(RegisterRequest request) {
        if (request.role() != AccountRole.CUSTOMER && request.role() != AccountRole.INSTITUTION) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        String phone = AccountCredentials.normalizePhone(request.phone(), ErrorCode.INVALID_REQUEST);
        AccountCredentials.checkPassword(request.password(), 8, ErrorCode.INVALID_REQUEST);
        if (request.confirmPassword() != null && !request.password().equals(request.confirmPassword())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var account = new AccountEntity();
        account.setPhone(phone);
        account.setNickname(request.nickname() == null || request.nickname().isBlank() ? null : request.nickname().strip());
        account.setEmail(request.email() == null || request.email().isEmpty() ? null : request.email());
        account.setRole(request.role());
        account.setPasswordHash(passwords.encode(request.password()));
        try {
            accounts.insert(account);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ErrorCode.PHONE_ALREADY_REGISTERED);
        }
        if (request.role() == AccountRole.CUSTOMER) {
            wallets.createForCustomer(account.getId());
        }
        return AccountResponse.from(account);
    }

    public LoginResponse login(LoginRequest request) {
        boolean legacy = request.identifier() == null;
        var failure = legacy ? ErrorCode.BAD_CREDENTIALS : ErrorCode.INVALID_LOGIN;
        AccountCredentials.checkPassword(request.password(), 1, ErrorCode.BAD_CREDENTIALS);
        var account = legacy
                ? accounts.findForLogin(AccountCredentials.normalizePhone(request.phone(), failure))
                : findByIdentifier(accounts, request.identifier(), request.role());
        if (legacy && account != null && request.role() != null && account.getRole() != request.role()) {
            account = null;
        }
        boolean correct = passwords.matches(request.password(), account == null ? dummyHash : account.getPasswordHash());
        if (!correct || account == null || account.getStatus() != AccountStatus.ACTIVE || account.isPasswordResetRequired()) {
            throw new BusinessException(failure);
        }
        if (accounts.recordLogin(account.getId(), account.getCredentialVersion(), LocalDateTime.now(clock)) != 1) {
            throw new BusinessException(failure);
        }
        return new LoginResponse(tokens.issue(account.getId(), account.getCredentialVersion()),
                "Bearer", tokens.expiresInSeconds(), AccountResponse.from(account,
                        account.getRole() == AccountRole.ADMIN && owners.isOwner(account.getId())));
    }

    static AccountEntity findByIdentifier(AccountMapper accounts, String identifier, AccountRole role) {
        if (role == null || identifier == null || identifier.isBlank()) return null;
        String phone = AccountCredentials.phoneIfValid(identifier);
        if (phone != null) {
            var account = accounts.findForLogin(phone);
            if (account != null && account.getRole() == role) return account;
        }
        if (role == AccountRole.ADMIN && identifier.strip().equalsIgnoreCase("oyzx")) {
            var owner = accounts.findSiteOwnerForLogin();
            if (owner != null) return owner;
        }
        var matches = accounts.findByAlias(identifier.strip(), role);
        return matches.size() == 1 ? matches.getFirst() : null;
    }
}
