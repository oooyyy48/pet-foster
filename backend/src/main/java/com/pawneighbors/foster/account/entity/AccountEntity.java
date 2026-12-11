package com.pawneighbors.foster.account.entity;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import java.time.LocalDateTime;

public class AccountEntity {
    private Long staffInstitutionId;

    public Long getStaffInstitutionId() { return staffInstitutionId; }
    public void setStaffInstitutionId(Long staffInstitutionId) { this.staffInstitutionId = staffInstitutionId; }

    private Long id;
    private String phone;
    private String nickname;
    private String email;
    private String passwordHash;
    private AccountRole role;
    private AccountStatus status;
    private LocalDateTime lastLoginAt;
    private Long avatarFileId;
    private String recoveryCodeHash;
    private int recoveryFailedAttempts;
    private LocalDateTime recoveryWindowUntil;
    private boolean passwordResetRequired;
    private long credentialVersion;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public AccountRole getRole() { return role; }
    public void setRole(AccountRole role) { this.role = role; }
    public AccountStatus getStatus() { return status; }
    public void setStatus(AccountStatus status) { this.status = status; }
    public LocalDateTime getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(LocalDateTime lastLoginAt) { this.lastLoginAt = lastLoginAt; }
    public Long getAvatarFileId() { return avatarFileId; }
    public void setAvatarFileId(Long avatarFileId) { this.avatarFileId = avatarFileId; }
    public String getRecoveryCodeHash() { return recoveryCodeHash; }
    public void setRecoveryCodeHash(String recoveryCodeHash) { this.recoveryCodeHash = recoveryCodeHash; }
    public int getRecoveryFailedAttempts() { return recoveryFailedAttempts; }
    public void setRecoveryFailedAttempts(int attempts) { this.recoveryFailedAttempts = attempts; }
    public LocalDateTime getRecoveryWindowUntil() { return recoveryWindowUntil; }
    public void setRecoveryWindowUntil(LocalDateTime until) { this.recoveryWindowUntil = until; }
    public boolean isPasswordResetRequired() { return passwordResetRequired; }
    public void setPasswordResetRequired(boolean required) { this.passwordResetRequired = required; }
    public long getCredentialVersion() { return credentialVersion; }
    public void setCredentialVersion(long version) { this.credentialVersion = version; }
}
