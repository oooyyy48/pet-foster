package com.pawneighbors.foster.account.mapper;

import com.pawneighbors.foster.account.entity.AccountEntity;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface PasswordRecoveryMapper {
    @Select("SELECT EXISTS(SELECT 1 FROM account WHERE id = #{id} AND recovery_code_hash IS NOT NULL)")
    boolean hasCode(long id);

    @Select("SELECT id FROM account WHERE recovery_code_hash = #{hash}")
    Long findAccountId(String hash);

    @Select("""
            SELECT status, password_hash, password_reset_required, recovery_code_hash,
                   recovery_failed_attempts, recovery_window_until
            FROM account WHERE id = #{id} FOR UPDATE
            """)
    AccountEntity lock(long id);

    @Update("""
            UPDATE account SET recovery_code_hash = #{hash}, recovery_failed_attempts = 0,
                recovery_window_until = NULL WHERE id = #{id}
            """)
    void saveCode(long id, String hash);

    @Update("""
            UPDATE account SET recovery_failed_attempts = #{attempts}, recovery_window_until = #{until} WHERE id = #{id}
            """)
    void updateAttempts(long id, int attempts, LocalDateTime until);

    @Update("""
            UPDATE account SET password_hash = #{hash}, password_reset_required = FALSE,
                credential_version = credential_version + 1, recovery_code_hash = NULL,
                recovery_failed_attempts = 0, recovery_window_until = NULL WHERE id = #{id}
            """)
    void consumeCode(long id, String hash);
}
