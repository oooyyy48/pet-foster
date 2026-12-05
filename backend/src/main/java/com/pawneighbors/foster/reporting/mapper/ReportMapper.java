package com.pawneighbors.foster.reporting.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.reporting.dto.ReportResponses.PlatformOverview;
import com.pawneighbors.foster.reporting.dto.ReportResponses.Workload;
import com.pawneighbors.foster.reporting.model.ReportPeriod;
import com.pawneighbors.foster.reporting.model.ReportEventType;
import static com.pawneighbors.foster.community.mapper.ComplaintMapper.UNRESOLVED;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ReportMapper {
    List<DayRow> daily(Long institution, List<ReportPeriod.Day> days);

    @Select("""
            SELECT id, name FROM institution
            WHERE #{keyword} = '' OR CAST(id AS CHAR) = #{keyword} OR LOCATE(#{keyword}, name) > 0
            ORDER BY name, id LIMIT 20
            """)
    List<InstitutionRow> institutionOptions(String keyword);

    @Select("SELECT id, name FROM institution WHERE id = #{id}")
    InstitutionRow institution(long id);

    IPage<EventRow> events(IPage<EventRow> page, Long institution, ReportPeriod.Day window, ReportEventType metric);

    record InstitutionRow(long id, String name) {
    }

    record EventRow(long id, long orderId, String orderNo, String serviceName, LocalDateTime occurredAt, BigDecimal amount) {
    }

    @Select("""
            SELECT (SELECT COUNT(*) FROM account WHERE role = 'CUSTOMER') AS customers,
                   (SELECT COUNT(*) FROM account WHERE role = 'INSTITUTION') AS institution_accounts,
                   (SELECT COUNT(*) FROM account WHERE role = 'ADMIN') AS administrators,
                   (SELECT COUNT(*) FROM account WHERE status = 'DISABLED') AS disabled_accounts,
                   (SELECT COUNT(*) FROM institution WHERE status = 'APPROVED') AS approved_institutions,
                   (SELECT COUNT(*) FROM institution_review WHERE status = 'PENDING') AS pending_institutions,
                   (SELECT COUNT(*) FROM institution WHERE status = 'REJECTED') AS rejected_institutions,
                   (SELECT COUNT(*) FROM refund_request WHERE status = 'PENDING') AS pending_refunds,
                   (SELECT COUNT(*) FROM complaint WHERE
            """ + UNRESOLVED + """
                   ) AS open_complaints
            """)
    PlatformOverview overview();

    @Select("""
            SELECT id, JSON_UNQUOTE(JSON_EXTRACT(profile_snapshot, '$.name')) AS label, status, submitted_at AS queued_at
            FROM institution_review WHERE status = 'PENDING' ORDER BY submitted_at, id LIMIT 3
            """)
    List<TodoRow> oldestInstitutionReviews();

    @Select("""
            SELECT id, refund_no AS label, status, created_at AS queued_at
            FROM refund_request WHERE status = 'PENDING' ORDER BY created_at, id LIMIT 3
            """)
    List<TodoRow> oldestRefunds();

    @Select("""
            SELECT id, category AS label, status, created_at AS queued_at
            FROM complaint WHERE
            """ + UNRESOLVED + "\n" + """
            ORDER BY created_at, id LIMIT 3
            """)
    List<TodoRow> oldestComplaints();

    record TodoRow(long id, String label, String status, LocalDateTime queuedAt) {
    }

    @Select("""
            SELECT COUNT(CASE WHEN status = 'PENDING_CONFIRMATION' THEN 1 END) AS awaiting_confirmation,
                   COUNT(CASE WHEN status = 'AWAITING_PAYMENT' THEN 1 END) AS awaiting_payment,
                   COUNT(CASE WHEN status = 'CONFIRMED' AND check_in_date = #{today} THEN 1 END) AS check_ins,
                   COUNT(CASE WHEN status = 'CHECKED_IN' AND check_out_date = #{today} THEN 1 END) AS check_outs
            FROM foster_order WHERE institution_id = #{institution}
              AND status IN ('PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'CONFIRMED', 'CHECKED_IN')
            """)
    Workload workload(long institution, LocalDate today);

    record DayRow(LocalDate date, long createdOrders, long completedOrders, long payments, long refunds,
                  BigDecimal paidAmount, BigDecimal refundedAmount, BigDecimal topupAmount) {
        public DayRow plus(DayRow other) {
            return new DayRow(null, createdOrders + other.createdOrders, completedOrders + other.completedOrders,
                    payments + other.payments, refunds + other.refunds, paidAmount.add(other.paidAmount),
                    refundedAmount.add(other.refundedAmount), topupAmount.add(other.topupAmount));
        }
    }
}
