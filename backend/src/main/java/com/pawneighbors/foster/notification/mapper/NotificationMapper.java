package com.pawneighbors.foster.notification.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.notification.dto.NotificationResponse;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface NotificationMapper {
    String FIELDS = "id, category, title, content, resource_type, resource_id, read_at, created_at";

    record Row(long id, String category, String title, String content, String resourceType,
               long resourceId, LocalDateTime readAt, LocalDateTime createdAt) {
        public NotificationResponse toResponse() {
            return new NotificationResponse(Long.toString(id), category, title, content, resourceType,
                    Long.toString(resourceId), readAt == null ? null : readAt.toInstant(ZoneOffset.UTC),
                    createdAt.toInstant(ZoneOffset.UTC));
        }
    }

    @Select("<script>SELECT " + FIELDS + " FROM notification WHERE account_id = #{account}"
            + "<if test='unreadOnly'> AND read_at IS NULL</if> ORDER BY created_at DESC, id DESC</script>")
    IPage<Row> list(IPage<Row> page, long account, boolean unreadOnly);

    @Select("SELECT COUNT(*) FROM notification WHERE account_id = #{account} AND read_at IS NULL")
    long unread(long account);

    @Select("SELECT " + FIELDS + " FROM notification WHERE id = #{id} AND account_id = #{account}")
    Row find(long id, long account);

    @Update("UPDATE notification SET read_at = CURRENT_TIMESTAMP(3) WHERE id = #{id} AND account_id = #{account} AND read_at IS NULL")
    int read(long id, long account);
}
