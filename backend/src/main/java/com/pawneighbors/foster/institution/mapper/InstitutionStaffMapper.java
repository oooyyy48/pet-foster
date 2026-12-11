package com.pawneighbors.foster.institution.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.model.AccountStatus;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface InstitutionStaffMapper {
    record StaffRow(long id, String phone, String nickname, AccountStatus status, boolean staffDisabled,
                    LocalDateTime staffTempPasswordExpiresAt, LocalDateTime lastLoginAt) {}

    record Credential(String passwordHash, AccountStatus status, boolean staffDisabled, boolean passwordResetRequired,
                      long credentialVersion, LocalDateTime staffTempPasswordExpiresAt) {}

    String FIELDS = "id, phone, nickname, status, staff_disabled, staff_temp_password_expires_at, last_login_at";

    @Select("SELECT " + FIELDS + " FROM account WHERE staff_institution_id = #{institution} ORDER BY id DESC")
    IPage<StaffRow> list(Page<StaffRow> page, long institution);

    @Select("SELECT " + FIELDS + " FROM account WHERE staff_institution_id = #{institution} AND id = #{id} FOR UPDATE")
    StaffRow lock(long institution, long id);

    @Select("""
            SELECT password_hash, status, staff_disabled, password_reset_required, credential_version, staff_temp_password_expires_at
            FROM account WHERE staff_institution_id = #{institution} AND id = #{id} FOR UPDATE
            """)
    Credential lockCredential(long institution, long id);

    @Insert("""
            INSERT INTO account (phone, nickname, password_hash, role, staff_institution_id, staff_temp_password_expires_at)
            VALUES (#{phone}, #{name}, #{hash}, 'INSTITUTION', #{institution}, #{expires})
            """)
    void insert(long institution, String phone, String name, String hash, LocalDateTime expires);

    @Update("""
            UPDATE account SET staff_disabled = #{disabled}, credential_version = credential_version + 1
            WHERE staff_institution_id = #{institution} AND id = #{id}
            """)
    void setDisabled(long institution, long id, boolean disabled);

    @Update("""
            UPDATE account SET password_hash = #{hash}, staff_temp_password_expires_at = #{expires},
                password_reset_required = FALSE, credential_version = credential_version + 1,
                recovery_code_hash = NULL, recovery_failed_attempts = 0, recovery_window_until = NULL
            WHERE staff_institution_id = #{institution} AND id = #{id}
            """)
    void setPassword(long institution, long id, String hash, LocalDateTime expires);

    @Insert("""
            INSERT INTO institution_staff_audit (institution_id, actor_account_id, staff_account_id, action)
            VALUES (#{institution}, #{actor}, #{target}, #{action})
            """)
    void audit(long institution, long actor, long target, String action);
}
