package com.pawneighbors.foster.account.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.account.dto.response.AdminAccountResponse;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AdminAccountQueryMapper {
    @Select("""
            <script>
            SELECT id, phone, nickname, email, role, status, created_at, last_login_at FROM account
            WHERE 1 = 1
            <if test="role != null">AND role = #{role}</if>
            <if test="status != null">AND status = #{status}</if>
            <if test="keyword != null">AND (phone LIKE #{keyword} ESCAPE '!' OR nickname LIKE #{keyword} ESCAPE '!')</if>
            ORDER BY created_at DESC, id DESC
            </script>
            """)
    IPage<Row> list(IPage<Row> page, AccountRole role, AccountStatus status, String keyword);

    record Row(long id, String phone, String nickname, String email, AccountRole role, AccountStatus status,
               LocalDateTime createdAt, LocalDateTime lastLoginAt) {
        public AdminAccountResponse response() {
            return new AdminAccountResponse(Long.toString(id), phone, nickname, email, role, status,
                    createdAt.toInstant(ZoneOffset.UTC), lastLoginAt == null ? null : lastLoginAt.toInstant(ZoneOffset.UTC));
        }
    }
}
