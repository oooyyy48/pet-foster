package com.pawneighbors.foster.community.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import java.math.BigDecimal;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface FavoriteMapper {
    record Item(String institutionId, String name, String summary, String cityCode, String address,
                BigDecimal ratingAvg, int ratingCount, BigDecimal minNightlyPrice, String coverImage,
                String favoritedAt) {
    }

    @Select("""
            SELECT CAST(i.id AS CHAR) AS institution_id, i.name, LEFT(i.description, 160) AS summary,
                   i.city_code, i.address, i.rating_avg, i.rating_count,
                   (SELECT MIN(s.nightly_price) FROM service_package s
                    WHERE s.institution_id = i.id AND s.status = 'ACTIVE' AND s.archived_at IS NULL
                      AND s.nightly_price > 0) AS min_nightly_price,
                   (SELECT CONCAT('/api/v1/institutions/', i.id, '/media/', m.file_id)
                    FROM institution_media m JOIN media_file mf ON mf.id = m.file_id
                    WHERE m.institution_id = i.id AND mf.purpose = 'INSTITUTION_ENVIRONMENT'
                      AND mf.status = 'READY' AND mf.uploaded_by = i.owner_account_id
                    ORDER BY m.sort_order, m.id LIMIT 1) AS cover_image,
                   DATE_FORMAT(f.updated_at, '%Y-%m-%dT%H:%i:%sZ') AS favorited_at
            FROM favorite f JOIN institution i ON i.id = f.institution_id JOIN account a ON a.id = i.owner_account_id
            WHERE f.customer_account_id = #{customer} AND f.removed_at IS NULL AND i.status = 'APPROVED'
              AND a.status = 'ACTIVE' AND a.role = 'INSTITUTION' ORDER BY f.updated_at DESC, f.id DESC
            """)
    IPage<Item> list(IPage<Item> page, long customer);

    @Insert("""
            INSERT INTO favorite (customer_account_id, institution_id) VALUES (#{customer}, #{institution})
            ON DUPLICATE KEY UPDATE removed_at = NULL
            """)
    int save(long customer, long institution);

    @Update("""
            UPDATE favorite SET removed_at = CURRENT_TIMESTAMP(3)
            WHERE customer_account_id = #{customer} AND institution_id = #{institution} AND removed_at IS NULL
            """)
    int remove(long customer, long institution);
}
