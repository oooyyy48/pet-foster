package com.pawneighbors.foster.institution.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.model.AccountCredentials;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.mapper.InstitutionStaffMapper;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InstitutionStaffService {
    public record Staff(String id, String phone, String nickname, boolean storeDisabled, boolean platformDisabled,
                        Instant temporaryPasswordExpiresAt, Instant lastLoginAt) {
        static Staff of(InstitutionStaffMapper.StaffRow row) {
            return new Staff(Long.toString(row.id()), row.phone(), row.nickname(), row.staffDisabled(),
                    row.status() == AccountStatus.DISABLED, utc(row.staffTempPasswordExpiresAt()), utc(row.lastLoginAt()));
        }

        private static Instant utc(LocalDateTime time) { return time == null ? null : time.toInstant(ZoneOffset.UTC); }
    }

    public record TemporaryPassword(Staff staff, String temporaryPassword) {
        @Override public String toString() { return "TemporaryPassword[staffId=" + staff.id() + "]"; }
    }

    private final InstitutionAccess access;
    private final InstitutionStaffMapper staff;
    private final GeneratedIdMapper ids;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public InstitutionStaffService(InstitutionAccess access, InstitutionStaffMapper staff, GeneratedIdMapper ids,
                                   PasswordEncoder passwords, Clock clock) {
        this.access = access;
        this.staff = staff;
        this.ids = ids;
        this.passwords = passwords;
        this.clock = clock;
    }

    public PageResult<Staff> list(CurrentActor actor, long page, long size) {
        var institution = InstitutionAccess.requireApproved(access.getOwned(actor));
        var rows = staff.list(new Page<>(page, size), institution.id());
        return new PageResult<>(rows.getRecords().stream().map(Staff::of).toList(), rows.getTotal(), page, size);
    }

    @Transactional
    public TemporaryPassword create(CurrentActor actor, String phone, String nickname) {
        var normalizedPhone = AccountCredentials.normalizePhone(phone, ErrorCode.INVALID_REQUEST);
        long institution = InstitutionAccess.requireApproved(access.lockOptionalOwned(actor)).id();
        String secret = generatePassword();
        try {
            staff.insert(institution, normalizedPhone, nickname.strip(), passwords.encode(secret), expires());
        } catch (DuplicateKeyException ignored) {
            throw new BusinessException(ErrorCode.PHONE_ALREADY_REGISTERED);
        }
        long id = ids.lastInsertId();
        staff.audit(institution, actor.id(), id, "CREATED");
        return new TemporaryPassword(Staff.of(staff.lock(institution, id)), secret);
    }

    @Transactional
    public Staff setDisabled(CurrentActor actor, long id, boolean disabled) {
        long institution = InstitutionAccess.requireApproved(access.lockOptionalOwned(actor)).id();
        var row = requireStaff(institution, id);
        if (row.staffDisabled() != disabled) {
            staff.setDisabled(institution, id, disabled);
            staff.audit(institution, actor.id(), id, disabled ? "DISABLED" : "ENABLED");
            row = staff.lock(institution, id);
        }
        return Staff.of(row);
    }

    @Transactional
    public TemporaryPassword resetPassword(CurrentActor actor, long id) {
        long institution = InstitutionAccess.requireApproved(access.lockOptionalOwned(actor)).id();
        var row = requireStaff(institution, id);
        if (row.status() != AccountStatus.ACTIVE || row.staffDisabled()) {
            throw new BusinessException(ErrorCode.ACCOUNT_STATUS_CONFLICT);
        }
        String secret = generatePassword();
        staff.setPassword(institution, id, passwords.encode(secret), expires());
        staff.audit(institution, actor.id(), id, "PASSWORD_RESET");
        return new TemporaryPassword(Staff.of(staff.lock(institution, id)), secret);
    }

    @Transactional
    public void changePassword(CurrentActor actor, String currentPassword, String newPassword, String confirmPassword) {
        AccountCredentials.checkPassword(currentPassword, 1, ErrorCode.WRONG_CURRENT_PASSWORD);
        AccountCredentials.checkPassword(newPassword, 8, ErrorCode.INVALID_REQUEST);
        if (!newPassword.equals(confirmPassword) || newPassword.equals(currentPassword)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var account = access.lockStaffCredential(actor);
        if (account.staffTempPasswordExpiresAt() != null
                && !account.staffTempPasswordExpiresAt().isAfter(LocalDateTime.now(clock))) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        }
        if (!passwords.matches(currentPassword, account.passwordHash())) {
            throw new BusinessException(ErrorCode.WRONG_CURRENT_PASSWORD);
        }
        staff.setPassword(actor.staffInstitutionId(), actor.id(), passwords.encode(newPassword), null);
    }

    private InstitutionStaffMapper.StaffRow requireStaff(long institution, long id) {
        var row = staff.lock(institution, id);
        if (row == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        return row;
    }

    private String generatePassword() {
        byte[] bytes = new byte[18];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private LocalDateTime expires() { return LocalDateTime.now(clock).plusHours(24).truncatedTo(ChronoUnit.MILLIS); }
}
