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
            VALUES (#{key}, #{recipient}, #{category}, #{title}, #{content}, #{resourceType}, #{resourceId})
            ON DUPLICATE KEY UPDATE event_key = notification_outbox.event_key
            """)
    int enqueueOnce(String key, long recipient, String category, String title, String content, String resourceType, long resourceId);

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
            SELECT id, attempts, account_id FROM notification_outbox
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

    record DueTask(long id, int attempts,long accountId) {
    }

    @Insert("""
            INSERT INTO notification_outbox (event_key, account_id, category, title, content, resource_type, resource_id)
            VALUES (#{eventKey}, #{recipient}, #{category}, #{title}, #{content}, 'ORDER', #{orderId})
            """)
    int notifyOrder(String eventKey, long recipient, String category, String title, String content, long orderId);

    @Insert("""
            INSERT INTO notification_outbox (event_key, account_id, category, title, content, resource_type, resource_id)
            SELECT #{key},a.id,'ORDER_STATUS',#{title},#{content},'ORDER',o.id
            FROM foster_order o JOIN account a ON a.staff_institution_id=o.institution_id
            WHERE o.id=#{orderId} AND a.status='ACTIVE' AND NOT a.staff_disabled AND a.staff_temp_password_expires_at IS NULL
            ON DUPLICATE KEY UPDATE event_key = notification_outbox.event_key
            """)
    int notifyStaff(String key,long orderId,String title,String content);

    @Insert("""
            INSERT INTO notification_outbox (event_key,account_id,category,title,content,resource_type,resource_id)
            SELECT CONCAT('order:deadline:',o.id,':',o.status),a.id,'ORDER_STATUS','接单即将截止','请及时确认预约。','ORDER',o.id
            FROM foster_order o JOIN account a ON a.staff_institution_id=o.institution_id
            WHERE o.status='PENDING_CONFIRMATION' AND o.confirmation_deadline_at>UTC_TIMESTAMP(3)
              AND o.confirmation_deadline_at<=UTC_TIMESTAMP(3)+INTERVAL 30 MINUTE
              AND a.status='ACTIVE' AND NOT a.staff_disabled AND a.staff_temp_password_expires_at IS NULL
            ON DUPLICATE KEY UPDATE event_key=notification_outbox.event_key
            """)
    int staffDeadlines();

    @Insert("""
            INSERT INTO notification_outbox (event_key, account_id, category, title, content, resource_type, resource_id)
            SELECT CONCAT('order:deadline:', o.id, ':', o.status),
              CASE WHEN o.status = 'PENDING_CONFIRMATION' THEN i.owner_account_id ELSE o.customer_account_id END,
              'ORDER_STATUS',
              CASE WHEN o.status = 'PENDING_CONFIRMATION' THEN '接单即将截止' ELSE '付款即将截止' END,
              '预约即将到期，请打开订单查看截止时间并办理。', 'ORDER', o.id
            FROM foster_order o JOIN institution i ON i.id = o.institution_id
            WHERE (o.status = 'PENDING_CONFIRMATION' AND o.confirmation_deadline_at > UTC_TIMESTAMP(3)
                   AND o.confirmation_deadline_at <= UTC_TIMESTAMP(3) + INTERVAL 30 MINUTE)
               OR (o.status = 'AWAITING_PAYMENT' AND o.pay_deadline_at > UTC_TIMESTAMP(3)
                   AND o.pay_deadline_at <= UTC_TIMESTAMP(3) + INTERVAL 5 MINUTE)
            ON DUPLICATE KEY UPDATE event_key = notification_outbox.event_key
            """)
    int remindUpcomingOrderDeadlines();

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

    @Insert("""
            INSERT INTO notification_outbox (event_key, account_id, category, title, content, resource_type, resource_id)
            VALUES (#{eventKey}, #{recipient}, 'REVIEW', '收到新的寄养评价', '有新的用户评价，请及时查看并回复。',
                    'REVIEW', #{reviewId})
            """)
    int notifyReview(String eventKey, long recipient, long reviewId);

    @Insert("""
            INSERT INTO notification_outbox (event_key, account_id, category, title, content, resource_type, resource_id)
            SELECT #{eventKey}, id, 'REVIEW_REPORT', '收到评价举报', '有机构提交了对用户评价的举报，请核查处理。',
                   'REVIEW', #{reviewId}
            FROM account WHERE role = 'ADMIN' AND status = 'ACTIVE' ORDER BY id
            """)
    int notifyReviewModerators(String eventKey, long reviewId);
}
