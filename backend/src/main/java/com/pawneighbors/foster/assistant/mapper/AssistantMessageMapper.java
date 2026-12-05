package com.pawneighbors.foster.assistant.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.assistant.model.AssistantTypes.Message;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AssistantMessageMapper {
    @Insert("INSERT INTO assistant_message (run_id, role, content) VALUES (#{run}, #{role}, #{content})")
    int add(long run, String role, String content);

    @Select("SELECT content FROM assistant_message WHERE run_id = #{run} AND role = #{role}")
    String content(long run, String role);

    @Select("""
            SELECT m.id, m.run_id, m.role, m.content, m.created_at,
                IF(m.role = 'ASSISTANT', r.action_type, NULL) AS action_type,
                IF(m.role = 'ASSISTANT', r.action_order_id, NULL) AS action_order_id,
                f.rating, f.reason AS feedback_reason
            FROM assistant_message m
            JOIN assistant_run_log r ON r.id = m.run_id
            LEFT JOIN assistant_feedback f ON f.run_id = r.id AND m.role = 'ASSISTANT'
            WHERE r.conversation_id = #{conversation}
            ORDER BY m.id DESC
            """)
    IPage<Message> list(IPage<Message> page, long conversation);
}
