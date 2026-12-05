package com.pawneighbors.foster.community.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.community.dto.ComplaintResponse;
import com.pawneighbors.foster.community.model.ComplaintStatus;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ComplaintMapper {
    String UNRESOLVED = "status IN ('OPEN', 'IN_PROGRESS')";
    String FIELDS = """
            c.id, c.order_id, c.opened_by, c.category, c.description, c.status, c.closed_by, c.closed_at,
            c.resolution, c.created_at
            """;

    record Row(long id, long orderId, long openedBy, String category, String description, ComplaintStatus status,
               Long closedBy, LocalDateTime closedAt, String resolution, LocalDateTime createdAt) {
        public ComplaintResponse toResponse() {
            return new ComplaintResponse(Long.toString(id), Long.toString(orderId), Long.toString(openedBy), category,
                    description, status, closedBy == null ? null : closedBy.toString(),
                    closedAt == null ? null : closedAt.toInstant(ZoneOffset.UTC), resolution, createdAt.toInstant(ZoneOffset.UTC));
        }
    }

    record Entry(long id, long actorAccountId, String entryType, String content, ComplaintStatus fromStatus,
                 ComplaintStatus toStatus, LocalDateTime createdAt) {
        public ComplaintResponse.Entry toResponse() {
            return new ComplaintResponse.Entry(Long.toString(id), Long.toString(actorAccountId), entryType,
                    content, fromStatus, toStatus, createdAt.toInstant(ZoneOffset.UTC));
        }
    }

    @Select("SELECT " + FIELDS + " FROM complaint c WHERE c.id = #{id}")
    Row find(long id);

    @Select("SELECT " + FIELDS + " FROM complaint c WHERE c.id = #{id} FOR UPDATE")
    Row lock(long id);

    @Select("SELECT " + FIELDS + " FROM complaint c WHERE c.order_id = #{orderId} AND c.opened_by = #{customer} ORDER BY c.id DESC")
    List<Row> listOrder(long orderId, long customer);

    @Select("<script>SELECT " + FIELDS + " FROM complaint c JOIN foster_order o ON o.id = c.order_id"
            + " WHERE o.institution_id = #{institution}<if test='status != null'> AND c.status = #{status}</if>"
            + " ORDER BY c.created_at DESC, c.id DESC</script>")
    IPage<Row> listInstitution(IPage<Row> page, long institution, ComplaintStatus status);

    @Select("<script>SELECT " + FIELDS + " FROM complaint c WHERE 1=1"
            + "<if test='status != null'> AND c.status = #{status}</if>"
            + "<if test='unresolved'> AND " + UNRESOLVED + "</if>"
            + " ORDER BY c.created_at DESC, c.id DESC</script>")
    IPage<Row> listAdmin(IPage<Row> page, ComplaintStatus status, boolean unresolved);

    @Select("""
            <script>
            SELECT id, actor_account_id, entry_type, content, from_status, to_status, created_at
            FROM complaint_entry WHERE complaint_id = #{id}
            <if test="!internal">AND entry_type &lt;&gt; 'ADMIN_NOTE'</if>
            ORDER BY created_at, id
            </script>
            """)
    List<Entry> history(long id, boolean internal);

    @Insert("INSERT INTO complaint (order_id, opened_by, category, description) VALUES (#{orderId}, #{customer}, #{category}, #{description})")
    int create(long orderId, long customer, String category, String description);

    @Insert("""
            INSERT INTO complaint_entry (complaint_id, actor_account_id, entry_type, content, from_status, to_status)
            VALUES (#{id}, #{actor}, #{type}, #{content}, #{previous,jdbcType=VARCHAR}, #{next,jdbcType=VARCHAR})
            """)
    int append(long id, long actor, String type, String content, ComplaintStatus previous, ComplaintStatus next);

    @Update("UPDATE complaint SET status = 'IN_PROGRESS' WHERE id = #{id}")
    int progress(long id);

    @Update("""
            UPDATE complaint SET status = #{status}, closed_by = #{admin}, closed_at = CURRENT_TIMESTAMP(3),
                                 resolution = #{reason} WHERE id = #{id}
            """)
    int close(long id, ComplaintStatus status, long admin, String reason);
}
