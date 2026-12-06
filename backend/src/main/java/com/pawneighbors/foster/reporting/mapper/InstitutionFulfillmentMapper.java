package com.pawneighbors.foster.reporting.mapper;

import com.pawneighbors.foster.reporting.dto.ReportResponses.FulfillmentCounts;
import com.pawneighbors.foster.reporting.model.FulfillmentQueue;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface InstitutionFulfillmentMapper {
    String CHECK_IN = "o.status = 'CONFIRMED' AND o.check_in_date = #{today}";
    String DAILY_RECORD = """
            o.status IN ('CHECKED_IN', 'REFUND_PENDING') AND #{now} >= o.checked_in_at AND o.checked_out_at IS NULL
            AND NOT EXISTS (SELECT 1 FROM health_record h WHERE h.order_id = o.id AND h.record_date = #{today})
            """;
    String CHECK_OUT = "o.status = 'CHECKED_IN' AND #{today} >= o.check_out_date";

    @Select("SELECT COUNT(CASE WHEN " + CHECK_IN + " THEN 1 END) AS check_ins,"
            + " COUNT(CASE WHEN " + DAILY_RECORD + " THEN 1 END) AS daily_records,"
            + " COUNT(CASE WHEN " + CHECK_OUT + " THEN 1 END) AS check_outs,"
            + """
                   COUNT(CASE WHEN o.status = 'PENDING_CONFIRMATION' THEN 1 END) AS awaiting_confirmation,
                   COUNT(CASE WHEN o.status = 'AWAITING_PAYMENT' THEN 1 END) AS awaiting_payment,
                   COUNT(CASE WHEN o.status = 'CHECKED_IN' AND o.check_out_date < #{today} THEN 1 END) AS overdue_check_outs
            FROM foster_order o
            WHERE o.institution_id = #{institution} AND o.status IN
              ('PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'CONFIRMED', 'CHECKED_IN', 'REFUND_PENDING')
            """)
    FulfillmentCounts counts(long institution, LocalDate today, LocalDateTime now);

    @Select("""
            <script>
            SELECT o.id, o.order_no, p.name AS pet_name, o.service_name_snapshot AS service_name,
                   o.check_in_date AS check_in, o.check_out_date AS check_out, o.confirmation_deadline_at
            FROM foster_order o JOIN pet p ON p.id = o.pet_id
            WHERE o.institution_id = #{institution} AND
            <choose>
              <when test="queue.name() == 'ACCEPT'">
                o.status = 'PENDING_CONFIRMATION'
                ORDER BY o.confirmation_deadline_at IS NULL, o.confirmation_deadline_at, o.id
              </when>
              <when test="queue.name() == 'CHECK_IN'">
            """ + CHECK_IN + """
                ORDER BY o.id
              </when>
              <when test="queue.name() == 'DAILY_RECORD'">
            """ + DAILY_RECORD + """
                ORDER BY o.check_out_date, o.checked_in_at, o.id
              </when>
              <otherwise>
            """ + CHECK_OUT + """
                ORDER BY o.check_out_date, o.id
              </otherwise>
            </choose>
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Row> queue(long institution, LocalDate today, LocalDateTime now, FulfillmentQueue queue, long limit, long offset);

    record Row(long id, String orderNo, String petName, String serviceName, LocalDate checkIn, LocalDate checkOut,
               LocalDateTime confirmationDeadlineAt) {
    }
}
