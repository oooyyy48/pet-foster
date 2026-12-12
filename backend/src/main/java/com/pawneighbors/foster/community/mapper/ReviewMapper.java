package com.pawneighbors.foster.community.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.community.dto.ReviewResponse;
import com.pawneighbors.foster.community.model.ReviewReportStatus;
import com.pawneighbors.foster.community.model.ReviewStatus;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ReviewMapper {
    String SELECT = """
            SELECT r.id, r.order_id, o.customer_account_id AS customer_id, o.institution_id,
                   a.nickname, r.stars, r.content, r.reply_text, r.replied_at, r.created_at,
                   r.status, r.hidden_reason,
                   (SELECT rr.status FROM review_report rr WHERE rr.review_id = r.id
                    ORDER BY rr.created_at DESC, rr.id DESC LIMIT 1) AS report_status
            FROM review r JOIN foster_order o ON o.id = r.order_id JOIN account a ON a.id = o.customer_account_id
            """;

    record Row(long id, long orderId, long customerId, long institutionId, String nickname, int stars,
               String content, String replyText, LocalDateTime repliedAt, LocalDateTime createdAt,
               ReviewStatus status, String hiddenReason, ReviewReportStatus reportStatus) {
        public ReviewResponse toResponse(boolean showOrder) {
            return new ReviewResponse(Long.toString(id), showOrder ? Long.toString(orderId) : null,
                    nickname, stars, content, replyText, repliedAt == null ? null : repliedAt.toInstant(ZoneOffset.UTC),
                    createdAt.toInstant(ZoneOffset.UTC), showOrder ? status : ReviewStatus.VISIBLE,
                    showOrder ? hiddenReason : null, showOrder ? reportStatus : null);
        }
    }

    @Select(SELECT + " WHERE r.id = #{id}")
    Row find(long id);

    @Select(SELECT + " WHERE r.id = #{id} AND o.institution_id = #{institutionId}")
    Row findInstitution(long id, long institutionId);

    @Select(SELECT + " WHERE r.order_id = #{orderId}")
    Row findOrder(long orderId);

    @Select(SELECT + " WHERE r.status = 'VISIBLE' AND o.institution_id = #{institutionId}"
            + " ORDER BY r.created_at DESC, r.id DESC")
    IPage<Row> listPublic(IPage<Row> page, long institutionId);

    @Select(SELECT + " WHERE o.institution_id = #{institutionId} ORDER BY r.created_at DESC, r.id DESC")
    IPage<Row> listOwned(IPage<Row> page, long institutionId);

    @Insert("INSERT INTO review (order_id, stars, content) VALUES (#{order}, #{stars}, #{content})")
    int insert(long order, int stars, String content);

    @Update("""
            UPDATE review SET reply_text = #{reply}, replied_by = #{actor}, replied_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND replied_at IS NULL
            """)
    int reply(long id, long actor, String reply);
}
