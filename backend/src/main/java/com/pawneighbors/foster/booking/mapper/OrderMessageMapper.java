package com.pawneighbors.foster.booking.mapper;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface OrderMessageMapper {
    record Message(long id, long senderId, String content, LocalDateTime createdAt) {
    }

    @Select("""
            SELECT id, sender_id, content, created_at FROM order_message
            WHERE order_id = #{orderId} ORDER BY id DESC LIMIT 50
            """)
    List<Message> latest(long orderId);

    @Select("""
            SELECT id, sender_id, content, created_at FROM order_message
            WHERE order_id = #{orderId} AND id > #{after} ORDER BY id LIMIT 50
            """)
    List<Message> after(long orderId, long after);

    @Select("""
            SELECT id, sender_id, content, created_at FROM order_message
            WHERE order_id = #{orderId} AND id < #{before} ORDER BY id DESC LIMIT 50
            """)
    List<Message> before(long orderId, long before);

    @Select("""
            SELECT id, sender_id, content, created_at FROM order_message
            WHERE order_id = #{orderId} AND sender_id = #{sender} AND client_message_id = #{requestId}
            FOR UPDATE
            """)
    Message byRequest(long orderId, long sender, String requestId);

    @Insert("""
            INSERT INTO order_message (order_id, sender_id, client_message_id, content)
            VALUES (#{orderId}, #{sender}, #{requestId}, #{content})
            ON DUPLICATE KEY UPDATE id = order_message.id
            """)
    int insert(long orderId, long sender, String requestId, String content);
}
