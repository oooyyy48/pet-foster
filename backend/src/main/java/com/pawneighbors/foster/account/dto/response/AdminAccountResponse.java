package com.pawneighbors.foster.account.dto.response;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import java.time.Instant;

public record AdminAccountResponse(String id, String phone, String nickname, String email,
                                   AccountRole role, AccountStatus status, Instant createdAt, Instant lastLoginAt) {
}
