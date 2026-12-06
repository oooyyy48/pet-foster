package com.pawneighbors.foster.admin.mapper;

import com.pawneighbors.foster.admin.model.AdminPermission;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AdminPermissionMapper {
    @Select("""
            SELECT EXISTS (
                SELECT 1 FROM admin_permission
                WHERE account_id = #{accountId} AND permission_code = #{permission}
            )
            """)
    boolean exists(long accountId, AdminPermission permission);

    @Insert("""
            INSERT INTO admin_permission (account_id, permission_code)
            VALUES (#{accountId}, #{permission})
            ON DUPLICATE KEY UPDATE permission_code = admin_permission.permission_code
            """)
    int grant(long accountId, AdminPermission permission);

    @Delete("DELETE FROM admin_permission WHERE account_id = #{accountId} AND permission_code = #{permission}")
    int revoke(long accountId, AdminPermission permission);
}
