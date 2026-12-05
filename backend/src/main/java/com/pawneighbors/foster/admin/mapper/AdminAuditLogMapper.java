package com.pawneighbors.foster.admin.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AdminAuditLogMapper {
    @Insert("""
            INSERT INTO admin_audit_log (admin_account_id, action, resource_type, resource_id, reason, change_summary)
            VALUES (#{adminId}, #{action}, #{resourceType}, #{resourceId}, #{reason},
                    CAST(#{changeSummary,jdbcType=VARCHAR} AS JSON))
            """)
    int append(long adminId, String action, String resourceType, long resourceId, String reason, String changeSummary);
}
