package com.pawneighbors.foster.community.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import java.math.BigDecimal;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface FavoriteMapper {
    record Item(String institutionId, String name, String cityCode, String address, BigDecimal ratingAvg) {
    }

    @Select("""
            SELECT CAST(i.id AS CHAR) AS institution_id, i.name, i.city_code, i.address, i.rating_avg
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
