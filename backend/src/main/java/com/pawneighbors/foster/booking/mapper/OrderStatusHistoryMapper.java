package com.pawneighbors.foster.booking.mapper;

import com.pawneighbors.foster.booking.entity.OrderHistory;
import com.pawneighbors.foster.booking.model.OrderStatus;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface OrderStatusHistoryMapper {
    @Select("""
            SELECT from_status, to_status, actor_type, actor_account_id, reason_code, reason_text, created_at
            FROM order_status_history WHERE order_id = #{id} ORDER BY created_at, id
            """)
    List<OrderHistory> list(long id);

    @Insert("""
            INSERT INTO order_status_history (order_id, from_status, to_status, actor_type, actor_account_id, reason_code, reason_text)
            VALUES (#{id}, #{from,jdbcType=VARCHAR}, #{to}, #{actorType}, #{actorId,jdbcType=BIGINT}, #{code}, #{reason})
            """)
    int insert(long id, OrderStatus from, OrderStatus to, String actorType, Long actorId, String code, String reason);
}
