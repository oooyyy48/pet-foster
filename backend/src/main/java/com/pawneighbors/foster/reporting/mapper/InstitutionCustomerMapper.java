package com.pawneighbors.foster.reporting.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.reporting.dto.ReportResponses.Customer;
import com.pawneighbors.foster.reporting.dto.ReportResponses.CustomerSummary;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface InstitutionCustomerMapper {
    /** Orders that still need the institution's attention or are under way. */
    String ACTIVE = "'PENDING_CONFIRMATION','AWAITING_PAYMENT','CONFIRMED','CHECKED_IN','REFUND_PENDING'";
    String SELECT = """
            SELECT a.id, a.nickname, a.phone, COUNT(*) AS order_count, MAX(o.created_at) AS last_order_at,
                   MIN(o.created_at) AS first_order_at,
                   COUNT(CASE WHEN o.status IN (""" + ACTIVE + """
            ) THEN 1 END) AS active_orders,
                   COUNT(CASE WHEN o.status = 'PENDING_CONFIRMATION' THEN 1 END) AS pending_orders,
                   COUNT(CASE WHEN o.status = 'CHECKED_IN' THEN 1 END) AS in_care_orders,
                   COUNT(CASE WHEN o.status = 'COMPLETED' THEN 1 END) AS completed_orders,
                   COALESCE(SUM(CASE WHEN o.status = 'COMPLETED' THEN o.total_amount END), 0) AS completed_amount
            FROM foster_order o JOIN account a ON a.id = o.customer_account_id
            WHERE o.institution_id = #{institution}
            """;
    String GROUP = " GROUP BY a.id, a.nickname, a.phone";

    @Select("<script>" + SELECT + """
            <if test="keyword != null">
              AND (LOCATE(#{keyword}, a.nickname) &gt; 0 OR LOCATE(#{keyword}, a.phone) &gt; 0
                OR EXISTS (SELECT 1 FROM foster_order ko JOIN pet kp ON kp.id = ko.pet_id
                  WHERE ko.institution_id = #{institution} AND ko.customer_account_id = a.id
                    AND LOCATE(#{keyword}, kp.name) &gt; 0))
            </if>
            """ + GROUP + """
            <choose>
              <when test="segment == 'FOLLOW_UP'">HAVING pending_orders &gt; 0</when>
              <when test="segment == 'ACTIVE'">HAVING active_orders &gt; 0</when>
              <when test="segment == 'RETURNING'">HAVING order_count &gt; 1</when>
            </choose>
            ORDER BY last_order_at DESC, a.id DESC
            </script>
            """)
    IPage<Row> list(IPage<Row> page, @Param("institution") long institution, @Param("keyword") String keyword,
                    @Param("segment") String segment);

    @Select(SELECT + " AND a.id = #{customer}" + GROUP)
    Row find(long institution, long customer);

    @Select("""
            SELECT COUNT(*) AS customers,
                   COUNT(CASE WHEN c.pending_orders > 0 THEN 1 END) AS follow_up,
                   COUNT(CASE WHEN c.active_orders > 0 THEN 1 END) AS active,
                   COUNT(CASE WHEN c.order_count > 1 THEN 1 END) AS returning_customers,
                   CAST(COALESCE(SUM(c.in_care_orders), 0) AS SIGNED) AS in_care
            FROM (SELECT COUNT(*) AS order_count,
                         COUNT(CASE WHEN o.status IN (""" + ACTIVE + """
            ) THEN 1 END) AS active_orders,
                         COUNT(CASE WHEN o.status = 'PENDING_CONFIRMATION' THEN 1 END) AS pending_orders,
                         COUNT(CASE WHEN o.status = 'CHECKED_IN' THEN 1 END) AS in_care_orders
                  FROM foster_order o WHERE o.institution_id = #{institution}
                  GROUP BY o.customer_account_id) c
            """)
    CustomerSummary summary(long institution);

    /** Pet names per customer at this institution, most recently booked first. */
    @Select("""
            <script>
            SELECT o.customer_account_id AS customer_id, p.name AS pet_name
            FROM foster_order o JOIN pet p ON p.id = o.pet_id
            WHERE o.institution_id = #{institution} AND o.customer_account_id IN
            <foreach collection='customers' item='id' open='(' separator=',' close=')'>#{id}</foreach>
            GROUP BY o.customer_account_id, p.id, p.name
            ORDER BY o.customer_account_id, MAX(o.created_at) DESC, p.id
            </script>
            """)
    List<PetRow> pets(@Param("institution") long institution, @Param("customers") List<Long> customers);

    record PetRow(long customerId, String petName) {
    }

    record Row(long id, String nickname, String phone, long orderCount, LocalDateTime lastOrderAt,
               LocalDateTime firstOrderAt, long activeOrders, long pendingOrders, long inCareOrders,
               long completedOrders, BigDecimal completedAmount) {
        public Customer response(List<String> pets) {
            return new Customer(Long.toString(id), nickname, phone, orderCount, lastOrderAt.toInstant(ZoneOffset.UTC),
                    firstOrderAt.toInstant(ZoneOffset.UTC), activeOrders, pendingOrders, inCareOrders, completedOrders,
                    completedAmount.setScale(2).toPlainString(), pets);
        }
    }
}
