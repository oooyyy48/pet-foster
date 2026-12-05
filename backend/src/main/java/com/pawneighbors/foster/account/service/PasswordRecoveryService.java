package com.pawneighbors.foster.account.service;

import com.pawneighbors.foster.account.mapper.PasswordRecoveryMapper;
import com.pawneighbors.foster.account.model.AccountCredentials;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasswordRecoveryService {
    private static final int MAX_ATTEMPTS = 5;
    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9_-]{32}");
    private final SecureRandom random = new SecureRandom();
    private final PasswordRecoveryMapper recovery;
    private final PasswordEncoder passwords;
    private final Clock clock;

    public PasswordRecoveryService(PasswordRecoveryMapper recovery, PasswordEncoder passwords, Clock clock) {
        this.recovery = recovery;
        this.passwords = passwords;
        this.clock = clock;
    }

    public boolean configured(CurrentActor actor) {
        return recovery.hasCode(actor.id());
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public String issue(CurrentActor actor, String currentPassword) {
        AccountCredentials.checkPassword(currentPassword, 1, ErrorCode.WRONG_CURRENT_PASSWORD);
        var account = recovery.lock(actor.id());
        if (account == null || account.getStatus() != AccountStatus.ACTIVE || account.isPasswordResetRequired()) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        }
        var now = LocalDateTime.now(clock);
        var until = account.getRecoveryWindowUntil();
        boolean inWindow = until != null && now.isBefore(until);
        int attempts = inWindow ? account.getRecoveryFailedAttempts() : 0;
        if (attempts >= MAX_ATTEMPTS) throw new BusinessException(ErrorCode.RECOVERY_RATE_LIMIT);
        if (!passwords.matches(currentPassword, account.getPasswordHash())) {
            recovery.updateAttempts(actor.id(), attempts + 1, inWindow ? until : now.plusMinutes(15));
            throw new BusinessException(ErrorCode.WRONG_CURRENT_PASSWORD);
        }
        byte[] secret = new byte[24];
        random.nextBytes(secret);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        recovery.saveCode(actor.id(), digest(code));
        return code;
    }

    @Transactional
    public void complete(String code, String newPassword, String confirmPassword) {
        AccountCredentials.checkPassword(newPassword, 8, ErrorCode.INVALID_REQUEST);
        if (!newPassword.equals(confirmPassword)) throw new BusinessException(ErrorCode.INVALID_REQUEST);
        String candidate = code.strip();
        if (!CODE.matcher(candidate).matches()) throw new BusinessException(ErrorCode.RECOVERY_UNAVAILABLE);
        String hash = digest(candidate);
        Long accountId = recovery.findAccountId(hash);
        if (accountId == null) throw new BusinessException(ErrorCode.RECOVERY_UNAVAILABLE);
        var account = recovery.lock(accountId);
        if (account == null || account.getStatus() != AccountStatus.ACTIVE || !hash.equals(account.getRecoveryCodeHash())) {
            throw new BusinessException(ErrorCode.RECOVERY_UNAVAILABLE);
        }
        recovery.consumeCode(accountId, passwords.encode(newPassword));
    }

    private static String digest(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException cause) {
            throw new IllegalStateException("SHA-256 is unavailable", cause);
        }
    }
}
