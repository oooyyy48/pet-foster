package com.pawneighbors.foster.finance.mapper;

import com.pawneighbors.foster.finance.model.CommissionRule;
import java.math.BigDecimal;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface CommissionMapper {
    @Select("SELECT version, first_rate, second_rate, third_rate FROM commission_rule ORDER BY version DESC LIMIT 1")
    CommissionRule current();

    @Select("SELECT version, first_rate, second_rate, third_rate FROM commission_rule WHERE version = #{version}")
    CommissionRule find(int version);

    @Select("SELECT version FROM commission_rule WHERE version = 1 FOR UPDATE")
    int lockPublication();

    @Select("SELECT version, first_rate, second_rate, third_rate FROM commission_rule ORDER BY version DESC LIMIT 1 FOR UPDATE")
    CommissionRule currentForPublication();

    @Insert("""
            INSERT INTO commission_rule (version, first_rate, second_rate, third_rate, created_by)
            VALUES (#{version}, #{first}, #{second}, #{third}, #{actor})
            """)
    void publish(int version, BigDecimal first, BigDecimal second, BigDecimal third, long actor);

    @Update("UPDATE foster_order SET commission_rule_version = #{version} WHERE id = #{orderId}")
    void snapshot(long orderId, int version);

    @Select("SELECT COALESCE(commission_rule_version, 1) FROM foster_order WHERE id = #{orderId}")
    int versionForOrder(long orderId);
}
