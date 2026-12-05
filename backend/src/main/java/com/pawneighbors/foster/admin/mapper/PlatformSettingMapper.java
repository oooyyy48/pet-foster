package com.pawneighbors.foster.admin.mapper;

import com.pawneighbors.foster.admin.entity.PlatformSettingEntity;
import com.pawneighbors.foster.admin.model.PlatformSettingKey;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface PlatformSettingMapper {
    @Select("""
            SELECT id, setting_key, CAST(setting_value AS CHAR) AS setting_value, version, updated_at
            FROM platform_setting WHERE setting_key = #{key}
            """)
    PlatformSettingEntity find(PlatformSettingKey key);

    @Select("""
            SELECT id, setting_key, CAST(setting_value AS CHAR) AS setting_value, version, updated_at
            FROM platform_setting ORDER BY setting_key
            """)
    List<PlatformSettingEntity> findAll();

    @Select("""
            SELECT id, setting_key, CAST(setting_value AS CHAR) AS setting_value, version, updated_at
            FROM platform_setting WHERE setting_key = #{key} FOR UPDATE
            """)
    PlatformSettingEntity lock(PlatformSettingKey key);

    @Update("""
            UPDATE platform_setting SET setting_value = CAST(#{value} AS JSON), version = version + 1,
                   updated_by = #{admin}, updated_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND version = #{version}
            """)
    int update(long id, int version, String value, long admin);
}
