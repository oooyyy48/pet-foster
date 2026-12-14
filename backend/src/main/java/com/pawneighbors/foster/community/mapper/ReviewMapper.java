package com.pawneighbors.foster.community.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.community.dto.CustomerReviewPage;
import com.pawneighbors.foster.community.dto.ReviewResponse;
import com.pawneighbors.foster.community.dto.ReviewSummary;
import com.pawneighbors.foster.community.model.ReviewReportStatus;
import com.pawneighbors.foster.community.model.ReviewStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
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

    record CustomerRow(long orderId, String institutionName, String petName, String species, String serviceName,
                       LocalDate checkInDate, LocalDate checkOutDate, int nights, Integer stars, String content,
                       LocalDateTime createdAt, String replyText, LocalDateTime repliedAt, ReviewStatus status,
                       String hiddenReason) {
        public CustomerReviewPage.Stay toStay() {
            var review = stars == null ? null : new CustomerReviewPage.Feedback(stars, content,
                    createdAt.toInstant(ZoneOffset.UTC), replyText,
                    repliedAt == null ? null : repliedAt.toInstant(ZoneOffset.UTC), status, hiddenReason);
            return new CustomerReviewPage.Stay(Long.toString(orderId), institutionName, petName, species,
                    serviceName, checkInDate, checkOutDate, nights, review);
        }
    }

    String CUSTOMER_SCOPE = """
            WHERE o.customer_account_id = #{customer} AND o.status = 'COMPLETED'
            """;

    @Select("""
            SELECT COUNT(*) AS `all`, COUNT(*) - COUNT(r.id) AS pending,
                   COUNT(r.id) AS reviewed, COUNT(r.replied_at) AS replied
            FROM foster_order o LEFT JOIN review r ON r.order_id = o.id
            """ + CUSTOMER_SCOPE)
    CustomerReviewPage.Counts customerCounts(@Param("customer") long customer);

    @Select("""
            <script>
            SELECT o.id AS order_id, i.name AS institution_name, p.name AS pet_name, p.species,
                   o.service_name_snapshot AS service_name, o.check_in_date, o.check_out_date, o.nights,
                   r.stars, r.content, r.created_at, r.reply_text, r.replied_at, r.status, r.hidden_reason
            FROM foster_order o LEFT JOIN review r ON r.order_id = o.id
            LEFT JOIN pet p ON p.id = o.pet_id LEFT JOIN institution i ON i.id = o.institution_id
            """ + CUSTOMER_SCOPE + """
            <choose>
              <when test="filter == 'PENDING'"> AND r.id IS NULL </when>
              <when test="filter == 'REVIEWED'"> AND r.id IS NOT NULL </when>
              <when test="filter == 'REPLIED'"> AND r.replied_at IS NOT NULL </when>
            </choose>
            ORDER BY (r.id IS NULL) DESC,
            <if test="filter == 'REPLIED'">r.replied_at DESC,</if>
            COALESCE(r.created_at, o.checked_out_at) DESC, o.id DESC
            </script>
            """)
    IPage<CustomerRow> listCustomer(IPage<CustomerRow> page, @Param("customer") long customer,
                                    @Param("filter") String filter);

    @Select(SELECT + " WHERE r.id = #{id}")
    Row find(long id);

    @Select(SELECT + " WHERE r.id = #{id} AND o.institution_id = #{institutionId}")
    Row findInstitution(long id, long institutionId);

    @Select(SELECT + " WHERE r.order_id = #{orderId}")
    Row findOrder(long orderId);

    @Select(SELECT + " WHERE r.status = 'VISIBLE' AND o.institution_id = #{institutionId}"
            + " ORDER BY r.created_at DESC, r.id DESC")
    IPage<Row> listPublic(IPage<Row> page, long institutionId);

    @Select("""
            <script>
            """ + SELECT + """
            WHERE o.institution_id = #{institutionId}
            <if test="replied != null">
              AND r.replied_at IS <if test="replied">NOT</if> NULL
            </if>
            <if test="stars != null"> AND r.stars = #{stars}</if>
            ORDER BY r.created_at DESC, r.id DESC
            </script>
            """)
    IPage<Row> listOwned(IPage<Row> page, @Param("institutionId") long institutionId,
                         @Param("replied") Boolean replied, @Param("stars") Integer stars);

    @Select("""
            SELECT COUNT(*) AS total, COUNT(CASE WHEN r.status = 'VISIBLE' THEN 1 END) AS visible,
                   AVG(CASE WHEN r.status = 'VISIBLE' THEN r.stars END) AS average_stars,
                   COUNT(CASE WHEN r.replied_at IS NULL THEN 1 END) AS pending,
                   COUNT(CASE WHEN r.status = 'VISIBLE' AND r.stars = 5 THEN 1 END) AS five_stars,
                   COUNT(CASE WHEN r.status = 'VISIBLE' AND r.stars = 4 THEN 1 END) AS four_stars,
                   COUNT(CASE WHEN r.status = 'VISIBLE' AND r.stars = 3 THEN 1 END) AS three_stars,
                   COUNT(CASE WHEN r.status = 'VISIBLE' AND r.stars = 2 THEN 1 END) AS two_stars,
                   COUNT(CASE WHEN r.status = 'VISIBLE' AND r.stars = 1 THEN 1 END) AS one_star
            FROM review r JOIN foster_order o ON o.id = r.order_id
            WHERE o.institution_id = #{institutionId}
            """)
    ReviewSummary summary(long institutionId);

    @Insert("INSERT INTO review (order_id, stars, content) VALUES (#{order}, #{stars}, #{content})")
    int insert(long order, int stars, String content);

    @Update("""
            UPDATE review SET reply_text = #{reply}, replied_by = #{actor}, replied_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND replied_at IS NULL
            """)
    int reply(long id, long actor, String reply);
}
