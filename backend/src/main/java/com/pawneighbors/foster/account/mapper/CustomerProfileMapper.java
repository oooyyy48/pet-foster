package com.pawneighbors.foster.account.mapper;

import com.pawneighbors.foster.account.dto.request.ProfileRequest;
import com.pawneighbors.foster.account.entity.CustomerProfile;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface CustomerProfileMapper {
    @Select("""
            SELECT a.id, a.phone, a.nickname, a.email, p.avatar_file_id, p.contact_preference
            FROM account a LEFT JOIN customer_profile p ON p.account_id = a.id
            WHERE a.id = #{accountId} AND a.status = 'ACTIVE' AND a.role = 'CUSTOMER'
            """)
    CustomerProfile find(long accountId);

    @Update("UPDATE account SET nickname = NULLIF(TRIM(#{profile.nickname}), ''), email = NULLIF(#{profile.email}, '') WHERE id = #{accountId}")
    int updateAccount(long accountId, ProfileRequest profile);

    @Insert("""
            INSERT INTO customer_profile (account_id, avatar_file_id, contact_preference)
            VALUES (#{accountId}, #{profile.avatarFileId}, #{profile.contactPreference})
            ON DUPLICATE KEY UPDATE avatar_file_id = #{profile.avatarFileId},
                                    contact_preference = #{profile.contactPreference}
            """)
    int save(long accountId, ProfileRequest profile);

    @Insert("""
            INSERT INTO customer_profile (account_id, avatar_file_id)
            VALUES (#{accountId}, #{avatarFileId})
            ON DUPLICATE KEY UPDATE avatar_file_id = #{avatarFileId}
            """)
    void saveAvatar(long accountId, long avatarFileId);
}
