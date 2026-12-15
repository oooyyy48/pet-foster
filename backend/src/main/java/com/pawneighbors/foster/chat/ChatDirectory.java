package com.pawneighbors.foster.chat;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChatDirectory {
    private final JdbcTemplate db;

    private final ApplicationEventPublisher events;

    public ChatDirectory(JdbcTemplate db, ApplicationEventPublisher events) {
        this.db = db;
        this.events = events;
    }

    public record Channel(long id, long conversation, long customer, long institution, Long orderId) {}
    public record Target(String conversationId, String channelId) {}
    public record Summary(String id, String name, String channelId, String preview, String lastAt, long unread) {}
    public record Topic(String id, String orderId, String pet, String start, String end, String status,
                        long unread, String firstUnread) {}
    public record Hit(String conversationId, String channelId, String messageId, String name, String content) {}

    // actor.id is always bound from the verified session. Staff never supply a store id.
    private static final String SCOPE = """
        FROM chat_conversation c JOIN institution i ON i.id=c.institution_id
        JOIN account a ON a.id=c.customer_id
        JOIN account viewer ON viewer.id=? AND (c.customer_id=viewer.id OR i.owner_account_id=viewer.id
          OR (viewer.staff_institution_id=i.id AND NOT viewer.staff_disabled
              AND viewer.staff_temp_password_expires_at IS NULL AND i.status='APPROVED'))
        """;
    private static final String UNREAD = """
        m.read_at IS NULL AND m.recalled_at IS NULL AND
        ((m.sender_id=c.customer_id) <> (viewer.id=c.customer_id))
        """;
    private static final String NAME = """
        IF(viewer.id=c.customer_id,i.name,COALESCE(NULLIF(a.nickname,''),CONCAT('客户 ',a.id)))
        """;
    private static final String TOPICS = """
        JOIN chat_channel h ON h.conversation_id=c.id
        LEFT JOIN foster_order o ON o.id=h.order_id LEFT JOIN pet p ON p.id=o.pet_id
        """;

    public Channel require(CurrentActor actor, long channelId) {
        return db.query("SELECT h.id,c.id,c.customer_id,c.institution_id,h.order_id " + SCOPE + TOPICS
                + " WHERE h.id=?", (rs, n) -> new Channel(rs.getLong(1),rs.getLong(2),rs.getLong(3),
                rs.getLong(4),rs.getObject(5,Long.class)), actor.id(), channelId).stream()
                .findFirst().orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    }

    public void attachOrder(long orderId) {
        db.update("""
            INSERT INTO chat_conversation(customer_id,institution_id)
            SELECT customer_account_id,institution_id FROM foster_order WHERE id=?
            ON DUPLICATE KEY UPDATE id=chat_conversation.id
            """,orderId);
        var conversation = db.queryForObject("""
            SELECT c.id FROM foster_order o JOIN chat_conversation c ON c.customer_id=o.customer_account_id
              AND c.institution_id=o.institution_id WHERE o.id=?
            """,Long.class,orderId);
        ensureChannel(conversation,null);
        ensureChannel(conversation,orderId);
        orderChanged(orderId);
    }

    public void orderChanged(long orderId) {
        db.query("""
            SELECT h.id,c.id,c.customer_id,c.institution_id,h.order_id
            FROM chat_channel h JOIN chat_conversation c ON c.id=h.conversation_id WHERE h.order_id=?
            """, (rs, n) -> new Channel(rs.getLong(1), rs.getLong(2), rs.getLong(3),
                rs.getLong(4), rs.getLong(5)), orderId)
            .forEach(channel -> events.publishEvent(
                new ChatService.Change("CHANNEL_CHANGED", channel, channel.customer(), 0)));
    }

    private void ensureChannel(long conversation, Long orderId) {
        db.update("""
            INSERT INTO chat_channel(conversation_id,order_id) VALUES (?,?)
            ON DUPLICATE KEY UPDATE id=chat_channel.id
            """,conversation,orderId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Target open(CurrentActor actor, Long institutionId, Long orderId) {
        if ((institutionId == null) == (orderId == null)) throw new BusinessException(ErrorCode.INVALID_REQUEST);
        if (orderId != null) {
            return db.query("SELECT c.id,h.id " + SCOPE + TOPICS + " WHERE h.order_id=?",
                    (rs,n) -> new Target(rs.getString(1),rs.getString(2)),actor.id(),orderId).stream()
                    .findFirst().orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        }
        actor.requireRole(AccountRole.CUSTOMER);
        requireOpen(institutionId);
        db.update("""
            INSERT INTO chat_conversation(customer_id,institution_id) VALUES (?,?)
            ON DUPLICATE KEY UPDATE id=chat_conversation.id
            """,actor.id(),institutionId);
        long id = db.queryForObject("SELECT id FROM chat_conversation WHERE customer_id=? AND institution_id=?",
                Long.class,actor.id(),institutionId);
        ensureChannel(id,null);
        return new Target(Long.toString(id),db.queryForObject(
                "SELECT id FROM chat_channel WHERE conversation_id=? AND order_id IS NULL",String.class,id));
    }

    public void requireOpen(long institution) {
        if (db.queryForObject("""
            SELECT COUNT(*) FROM institution i JOIN account a ON a.id=i.owner_account_id
            WHERE i.id=? AND i.status='APPROVED' AND a.status='ACTIVE'
            """, Integer.class,institution) != 1) throw new BusinessException(ErrorCode.NOT_FOUND);
    }

    public long unread(CurrentActor actor) {
        if (actor.role()==AccountRole.ADMIN) return 0;
        return db.queryForObject("SELECT COUNT(*) " + SCOPE +
                " JOIN chat_channel h ON h.conversation_id=c.id JOIN order_message m ON m.channel_id=h.id WHERE "
                + UNREAD,Long.class,actor.id());
    }

    public List<Summary> list(CurrentActor actor) {
        return db.query("SELECT c.id," + NAME + """
            ,last_msg.channel_id,CASE WHEN last_msg.recalled_at IS NOT NULL THEN '消息已撤回'
                WHEN last_msg.kind='IMAGE' THEN '[图片]' ELSE LEFT(last_msg.content,90) END,last_msg.created_at,
            (SELECT COUNT(*) FROM chat_channel h JOIN order_message m ON m.channel_id=h.id
                WHERE h.conversation_id=c.id AND
            """ + UNREAD + ") " + SCOPE + """
            LEFT JOIN order_message last_msg ON last_msg.id=(
                SELECT MAX(m.id) FROM chat_channel h JOIN order_message m ON m.channel_id=h.id
                WHERE h.conversation_id=c.id)
            WHERE last_msg.id IS NOT NULL OR viewer.id=c.customer_id OR EXISTS
                (SELECT 1 FROM chat_channel h WHERE h.conversation_id=c.id AND h.order_id IS NOT NULL)
            ORDER BY last_msg.id DESC,c.id DESC
            """, (rs,n) -> new Summary(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),
                rs.getTimestamp(5)==null?null:rs.getObject(5,java.time.LocalDateTime.class).toInstant(java.time.ZoneOffset.UTC).toString(),rs.getLong(6)),actor.id());
    }

    public List<Topic> channels(CurrentActor actor,long conversation) {
        return db.query("SELECT h.id,h.order_id,p.name,o.check_in_date,o.check_out_date,o.status,"
                + "COUNT(IF("+UNREAD+",m.id,NULL)),MIN(IF("+UNREAD+",m.id,NULL)) "
                + SCOPE + TOPICS + """
            LEFT JOIN order_message m ON m.channel_id=h.id WHERE c.id=?
            GROUP BY h.id,h.order_id,p.name,o.check_in_date,o.check_out_date,o.status
            ORDER BY MAX(m.id) DESC,h.id DESC
            """,(rs,n) -> new Topic(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),
                rs.getString(5),rs.getString(6),rs.getLong(7),rs.getString(8)),actor.id(),conversation);
    }

    public List<Hit> search(CurrentActor actor,String query) {
        String term=query.strip();
        if (term.isEmpty() || term.length()>100) throw new BusinessException(ErrorCode.INVALID_REQUEST);
        return db.query("SELECT c.id,h.id,m.id,"+NAME+",COALESCE(m.content,p.name,'日常咨询') "+SCOPE+TOPICS+"""
            LEFT JOIN order_message m ON m.channel_id=h.id AND m.recalled_at IS NULL AND LOCATE(?,m.content)>0
            WHERE (m.id IS NOT NULL OR LOCATE(?,p.name)>0 OR LOCATE(?,
            """+NAME+"""
            )>0) AND (viewer.id=c.customer_id OR h.order_id IS NOT NULL OR EXISTS
              (SELECT 1 FROM order_message x WHERE x.channel_id=h.id))
            ORDER BY m.id DESC,h.id DESC LIMIT 100
            """,(rs,n) -> new Hit(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5)),
            actor.id(),term,term,term);
    }
}
