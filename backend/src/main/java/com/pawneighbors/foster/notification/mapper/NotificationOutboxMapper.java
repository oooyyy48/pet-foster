package com.pawneighbors.foster.notification.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import java.util.List;

@Mapper
public interface NotificationOutboxMapper {
    @Insert("""
            INSERT INTO notification_outbox (event_key, account_id, category, title, content, resource_type, resource_id)
            VALUES (#{key}, #{recipient}, #{category}, #{title}, #{content}, #{resourceType}, #{resourceId})
            """)
    int enqueue(String key, long recipient, String category, String title, String content, String resourceType, long resourceId);

    @Insert("""
            INSERT INTO notification_outbox (event_key, account_id, category, title, content, resource_type, resource_id)
            SELECT #{key}, id, 'COMPLAINT', '收到新的投诉', '有一条订单投诉需要处理。', 'COMPLAINT', #{complaint}
            FROM account WHERE role = 'ADMIN' AND status = 'ACTIVE' ORDER BY id
            """)
    int notifyComplaintAdmins(String key, long complaint);

    @Select("""
            SELECT id FROM notification_outbox WHERE status = 'PENDING' AND next_attempt_at <= CURRENT_TIMESTAMP(3)
            ORDER BY next_attempt_at, id LIMIT 100
            """)
    List<Long> due();

    @Select("""
            SELECT id, attempts FROM notification_outbox
            WHERE id = #{id} AND status = 'PENDING' AND next_attempt_at <= CURRENT_TIMESTAMP(3) FOR UPDATE
            """)
    DueTask lockDue(long id);

    @Insert("""
            INSERT INTO notification (account_id, outbox_id, category, title, content, resource_type, resource_id)
            SELECT account_id, id, category, title, content, resource_type, resource_id FROM notification_outbox WHERE id = #{id}
            ON DUPLICATE KEY UPDATE outbox_id = notification.outbox_id
            """)
    int deliver(long id);

    @Update("UPDATE notification_outbox SET status = 'DELIVERED', delivered_at = CURRENT_TIMESTAMP(3) WHERE id = #{id}")
    int markDelivered(long id);

    @Update("""
            UPDATE notification_outbox SET attempts = attempts + 1,
                   next_attempt_at = TIMESTAMPADD(SECOND, #{seconds}, CURRENT_TIMESTAMP(3))
            WHERE id = #{id}
            """)
    int reschedule(long id, int seconds);

    record DueTask(long id, int attempts) {
    }

    @Insert("""
            INSERT INTO notification_outbox (event_key, account_id, category, title, content, resource_type, resource_id)
            VALUES (#{eventKey}, #{recipient}, #{category}, #{title}, #{content}, 'ORDER', #{orderId})
            """)
    int notifyOrder(String eventKey, long recipient, String category, String title, String content, long orderId);

    @Insert("""
            INSERT INTO notification_outbox (event_key, account_id, category, title, content, resource_type, resource_id)
            SELECT #{eventKey}, id, 'INSTITUTION_REVIEW', #{title}, #{content}, 'INSTITUTION_REVIEW', #{reviewId}
            FROM account WHERE role = 'ADMIN' AND status = 'ACTIVE' ORDER BY id
            """)
    int notifyAdministrators(String eventKey, String title, String content, long reviewId);

    @Insert("""
            INSERT INTO notification_outbox (event_key, account_id, category, title, content, resource_type, resource_id)
            VALUES (#{eventKey}, #{recipient}, 'INSTITUTION_REVIEW', #{title}, #{content}, 'INSTITUTION_REVIEW', #{reviewId})
            """)
    int notifyInstitution(String eventKey, String title, String content, long reviewId, long recipient);
}
