package com.pawneighbors.foster.booking.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.booking.entity.FosterOrder;
import com.pawneighbors.foster.booking.model.OrderException;
import com.pawneighbors.foster.booking.model.OrderStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AdminOrderQueryMapper {
    String PAYMENT_OVERDUE = "status = 'AWAITING_PAYMENT' AND pay_deadline_at &lt;= #{now}";
    String CHECK_IN_OVERDUE = """
            status IN ('PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'CONFIRMED') AND checked_in_at IS NULL
            AND (FALSE
            <foreach collection="zones" item="zone">
                OR (stay_time_zone = #{zone.id} AND check_in_date &lt; #{zone.today})
            </foreach>
            )
            """;
    String CHECK_OUT_OVERDUE = """
            status = 'CHECKED_IN' AND checked_out_at IS NULL
            AND (FALSE
            <foreach collection="zones" item="zone">
                OR (stay_time_zone = #{zone.id} AND check_out_date &lt; #{zone.today})
            </foreach>
            )
            """;

    @Select("""
            <script>
            SELECT
            """ + OrderMapper.COLUMNS + """
            FROM foster_order
            WHERE 1 = 1
            <if test="orderNo != null">AND order_no = #{orderNo}</if>
            <if test="institution != null">AND institution_id = #{institution}</if>
            <if test="status != null">AND status = #{status}</if>
            <choose>
                <when test="exception != null and exception.name() == 'PAYMENT_OVERDUE'">
                    AND """ + " " + PAYMENT_OVERDUE + """

                </when>
                <when test="exception != null and exception.name() == 'CHECK_IN_OVERDUE'">
                    AND """ + " " + CHECK_IN_OVERDUE + """
                </when>
                <when test="exception != null and exception.name() == 'CHECK_OUT_OVERDUE'">
                    AND """ + " " + CHECK_OUT_OVERDUE + """
                </when>
            </choose>
            ORDER BY created_at DESC, id DESC
            </script>
            """)
    IPage<FosterOrder> list(IPage<FosterOrder> page, String orderNo, Long institution, OrderStatus status,
                           OrderException exception, LocalDateTime now, List<ZoneDate> zones);

    @Select("""
            <script>
            SELECT
                (SELECT COUNT(*) FROM foster_order WHERE
            """ + PAYMENT_OVERDUE + """
                ) AS payment_overdue,
                (SELECT COUNT(*) FROM foster_order WHERE
            """ + CHECK_IN_OVERDUE + """
                ) AS check_in_overdue,
                (SELECT COUNT(*) FROM foster_order WHERE
            """ + CHECK_OUT_OVERDUE + """
                ) AS check_out_overdue
            </script>
            """)
    ExceptionCounts countExceptions(LocalDateTime now, List<ZoneDate> zones);

    @Select("""
            SELECT DISTINCT stay_time_zone FROM foster_order
            WHERE status IN ('PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'CONFIRMED', 'CHECKED_IN')
            """)
    List<String> activeZones();

    default List<ZoneDate> zoneDates(Instant now) {
        return activeZones().stream().map(zone -> new ZoneDate(zone, now.atZone(ZoneId.of(zone)).toLocalDate())).toList();
    }

    record ExceptionCounts(long paymentOverdue, long checkInOverdue, long checkOutOverdue) {
    }

    record ZoneDate(String id, LocalDate today) {
    }
}
