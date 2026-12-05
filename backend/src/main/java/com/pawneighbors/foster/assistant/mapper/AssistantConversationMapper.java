package com.pawneighbors.foster.assistant.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.assistant.model.AssistantTypes.*;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AssistantConversationMapper {
    String SELECT = """
            SELECT c.id, c.customer_account_id, c.status, c.last_message_at, c.created_at,
                   r.intent AS latest_intent, r.status AS latest_run_status
            FROM assistant_conversation c LEFT JOIN assistant_run_log r
              ON r.id = (SELECT MAX(l.id) FROM assistant_run_log l WHERE l.conversation_id = c.id)
            """;

    @Insert("INSERT INTO assistant_conversation (customer_account_id) VALUES (#{customer})")
    int create(long customer);

    @Select(SELECT + " WHERE c.id = #{id}")
    Conversation find(long id);

    @Select("""
            SELECT id, customer_account_id, status, last_message_at, created_at,
                   NULL AS latest_intent, NULL AS latest_run_status
            FROM assistant_conversation WHERE id = #{id} AND customer_account_id = #{customer} FOR UPDATE
            """)
    Conversation lockOwned(long id, long customer);

    @Select(SELECT + " WHERE c.customer_account_id = #{customer} ORDER BY c.last_message_at DESC, c.id DESC")
    IPage<Conversation> listOwned(IPage<Conversation> page, long customer);

    @Select("""
            <script>
            """ + SELECT + """
            WHERE 1=1
            <if test="status != null">AND c.status = #{status}</if>
            <if test="intent != null">AND r.intent = #{intent}</if>
            <if test="runStatus != null">AND r.status = #{runStatus}</if>
            <if test="from != null">AND c.updated_at &gt;= #{from}</if>
            <if test="to != null">AND c.updated_at &lt; #{to}</if>
            ORDER BY c.updated_at DESC, c.id DESC
            </script>
            """)
    IPage<Conversation> adminList(IPage<Conversation> page, ConversationStatus status, Intent intent, RunStatus runStatus,
                                  LocalDateTime from, LocalDateTime to);

    @Update("UPDATE assistant_conversation SET last_message_at = CURRENT_TIMESTAMP(3) WHERE id = #{id}")
    int touch(long id);

    @Update("UPDATE assistant_conversation SET status = 'CLOSED' WHERE id = #{id} AND status = 'ACTIVE'")
    int close(long id);
}
