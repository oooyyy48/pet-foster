package com.pawneighbors.foster.reporting.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.reporting.dto.ReportResponses.Customer;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface InstitutionCustomerMapper {
    String SELECT = """
            SELECT a.id, a.nickname, a.phone, COUNT(*) AS order_count, MAX(o.created_at) AS last_order_at
            FROM foster_order o JOIN account a ON a.id = o.customer_account_id
            WHERE o.institution_id = #{institution}
            """;
    String GROUP = " GROUP BY a.id, a.nickname, a.phone";

    @Select(SELECT + GROUP + " ORDER BY last_order_at DESC, a.id DESC")
    IPage<Row> list(IPage<Row> page, long institution);

    @Select(SELECT + " AND a.id = #{customer}" + GROUP)
    Row find(long institution, long customer);

    record Row(long id, String nickname, String phone, long orderCount, LocalDateTime lastOrderAt) {
        public Customer response() {
            return new Customer(Long.toString(id), nickname, phone, orderCount, lastOrderAt.toInstant(ZoneOffset.UTC));
        }
    }
}
