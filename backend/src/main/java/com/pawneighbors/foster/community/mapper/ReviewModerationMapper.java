package com.pawneighbors.foster.community.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.community.dto.AdminReviewResponse;
import com.pawneighbors.foster.community.dto.ReviewSummary;
import com.pawneighbors.foster.community.model.ReviewReportStatus;
import com.pawneighbors.foster.community.model.ReviewStatus;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ReviewModerationMapper {
    String SELECT = """
            SELECT r.id, r.order_id, o.institution_id, i.name AS institution_name, a.nickname,
                   r.stars, r.content, r.reply_text, r.replied_at, r.created_at, r.status, r.hidden_reason,
                   (SELECT rr.status FROM review_report rr WHERE rr.review_id = r.id
                    ORDER BY rr.created_at DESC, rr.id DESC LIMIT 1) AS report_status,
                   (SELECT rr.reason FROM review_report rr WHERE rr.review_id = r.id AND rr.status = 'PENDING'
                    ORDER BY rr.created_at, rr.id LIMIT 1) AS report_reason,
                   (SELECT rr.created_at FROM review_report rr WHERE rr.review_id = r.id AND rr.status = 'PENDING'
                    ORDER BY rr.created_at, rr.id LIMIT 1) AS report_created_at
            FROM review r JOIN foster_order o ON o.id = r.order_id
            JOIN institution i ON i.id = o.institution_id
            JOIN account a ON a.id = o.customer_account_id
            """;

    record AdminRow(long id, long orderId, long institutionId, String institutionName, String nickname, int stars,
                    String content, String replyText, LocalDateTime repliedAt, LocalDateTime createdAt,
                    ReviewStatus status, String hiddenReason, ReviewReportStatus reportStatus,
                    String reportReason, LocalDateTime reportCreatedAt) {
        public AdminReviewResponse toResponse() {
            return new AdminReviewResponse(Long.toString(id), Long.toString(orderId), Long.toString(institutionId),
                    institutionName, nickname, stars, content, replyText,
                    repliedAt == null ? null : repliedAt.toInstant(ZoneOffset.UTC),
                    createdAt.toInstant(ZoneOffset.UTC), status, hiddenReason, reportStatus, reportReason,
                    reportCreatedAt == null ? null : reportCreatedAt.toInstant(ZoneOffset.UTC));
        }
    }

    record Locked(long id, long orderId, long institutionId, ReviewStatus status) {
    }

    @Select("""
            SELECT COUNT(*) AS total, COUNT(CASE WHEN status = 'VISIBLE' THEN 1 END) AS visible,
                   AVG(CASE WHEN status = 'VISIBLE' THEN stars END) AS average_stars,
                   (SELECT COUNT(DISTINCT review_id) FROM review_report WHERE status = 'PENDING') AS pending,
                   COUNT(CASE WHEN status = 'VISIBLE' AND stars = 5 THEN 1 END) AS five_stars,
                   COUNT(CASE WHEN status = 'VISIBLE' AND stars = 4 THEN 1 END) AS four_stars,
                   COUNT(CASE WHEN status = 'VISIBLE' AND stars = 3 THEN 1 END) AS three_stars,
                   COUNT(CASE WHEN status = 'VISIBLE' AND stars = 2 THEN 1 END) AS two_stars,
                   COUNT(CASE WHEN status = 'VISIBLE' AND stars = 1 THEN 1 END) AS one_star
            FROM review
            """)
    ReviewSummary summary();

    @Select(SELECT + " WHERE r.id = #{id}")
    AdminRow find(long id);

    @Select("""
            SELECT r.id, r.order_id, o.institution_id, r.status
            FROM review r JOIN foster_order o ON o.id = r.order_id
            WHERE r.id = #{id} FOR UPDATE
            """)
    Locked lock(long id);

    @Select("""
            <script>
            """ + SELECT + """
             WHERE 1 = 1
            <if test="status != null"> AND r.status = #{status}</if>
            <if test="reported != null and reported"> AND EXISTS (
                SELECT 1 FROM review_report rr WHERE rr.review_id = r.id AND rr.status = 'PENDING'
            )</if>
            <if test="institutionId != null"> AND o.institution_id = #{institutionId}</if>
            <if test="keyword != null"> AND (
                r.content LIKE #{keyword} ESCAPE '!' OR a.nickname LIKE #{keyword} ESCAPE '!'
                OR i.name LIKE #{keyword} ESCAPE '!'
            )</if>
            ORDER BY r.created_at DESC, r.id DESC
            </script>
            """)
    IPage<AdminRow> list(IPage<AdminRow> page, @Param("status") ReviewStatus status,
                         @Param("reported") Boolean reported, @Param("institutionId") Long institutionId,
                         @Param("keyword") String keyword);

    @Update("""
            UPDATE review SET status = 'HIDDEN', hidden_reason = #{reason}, hidden_by = #{admin},
                   hidden_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND status = 'VISIBLE'
            """)
    int hide(long id, long admin, String reason);

    @Update("""
            UPDATE review SET status = 'VISIBLE', hidden_reason = NULL, hidden_by = NULL, hidden_at = NULL
            WHERE id = #{id} AND status = 'HIDDEN'
            """)
    int restore(long id);
}
