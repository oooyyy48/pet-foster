package com.pawneighbors.foster.account.mapper;

import com.pawneighbors.foster.account.entity.AccountEntity;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AccountMapper {
    @Insert("""
            INSERT INTO account (phone, nickname, email, password_hash, role)
            VALUES (#{phone}, #{nickname}, #{email}, #{passwordHash}, #{role})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(AccountEntity account);

    @Insert("""
            INSERT INTO account (phone, password_hash, role) VALUES (#{phone}, #{passwordHash}, 'ADMIN')
            ON DUPLICATE KEY UPDATE phone = account.phone
            """)
    int insertBootstrapAdmin(String phone, String passwordHash);

    @Select("SELECT EXISTS (SELECT 1 FROM account WHERE phone = #{phone})")
    boolean existsForBootstrap(String phone);

    @Select("SELECT id, password_hash, role, status FROM account WHERE phone = #{phone} FOR UPDATE")
    AccountEntity lockBootstrapAdmin(String phone);

    @Update("UPDATE account SET nickname = 'oyzx' WHERE id = #{id}")
    void assignSiteOwnerNickname(long id);

    @Select("""
            SELECT id, phone, nickname, email, password_hash, role, status, last_login_at,
                   password_reset_required, credential_version
            FROM account WHERE id = (SELECT account_id FROM site_owner WHERE id = 1)
            """)
    AccountEntity findSiteOwnerForLogin();

    @Select("""
            SELECT id, phone, nickname, email, password_hash, role, status, last_login_at,
                   password_reset_required, credential_version,
                   (SELECT avatar_file_id FROM customer_profile WHERE account_id = account.id) AS avatar_file_id
            FROM account WHERE phone = #{phone}
            """)
    AccountEntity findForLogin(String phone);

    @Select("""
            SELECT id, phone, nickname, email, password_hash, role, status, last_login_at,
                   password_reset_required, credential_version,
                   (SELECT avatar_file_id FROM customer_profile WHERE account_id = account.id) AS avatar_file_id
            FROM account WHERE role = #{role} AND (email = #{identifier} OR nickname = #{identifier})
            LIMIT 2
            """)
    List<AccountEntity> findByAlias(String identifier, AccountRole role);

    @Select("SELECT id, phone, role FROM account WHERE id = #{id} AND status = 'ACTIVE'")
    CurrentActor findActiveActor(long id);

    @Select("""
            SELECT id, phone, role FROM account
            WHERE id = #{id} AND status = 'ACTIVE' AND credential_version = #{version}
              AND NOT password_reset_required
            """)
    CurrentActor findSessionActor(long id, long version);

    @Select("""
            SELECT a.id, a.phone, a.role, a.nickname, a.email, p.avatar_file_id
            FROM account a LEFT JOIN customer_profile p ON p.account_id = a.id
            WHERE a.id = #{id} AND a.status = 'ACTIVE'
            """)
    AccountEntity findActiveProfile(long id);

    @Select("SELECT id, phone, role, status FROM account WHERE id = #{id} FOR UPDATE")
    AccountEntity lockById(long id);

    @Update("""
            UPDATE account SET last_login_at = #{now}
            WHERE id = #{id} AND status = 'ACTIVE' AND credential_version = #{version} AND NOT password_reset_required
            """)
    int recordLogin(long id, long version, LocalDateTime now);

    @Update("UPDATE account SET status = #{status} WHERE id = #{id}")
    int updateStatus(long id, AccountStatus status);
}
