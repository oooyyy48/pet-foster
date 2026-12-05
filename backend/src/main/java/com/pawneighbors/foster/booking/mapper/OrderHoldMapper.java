package com.pawneighbors.foster.booking.mapper;

import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface OrderHoldMapper {
    record Hold(long dayId, LocalDate stayDate) {
    }

    @Insert("INSERT INTO order_capacity_day (order_id, capacity_day_id) VALUES (#{orderId}, #{dayId})")
    int insert(long orderId, long dayId);

    @Select("""
            SELECT h.capacity_day_id AS day_id, d.stay_date FROM order_capacity_day h
            JOIN service_capacity_day d ON d.id = h.capacity_day_id
            WHERE h.order_id = #{orderId} AND h.status = 'HELD' ORDER BY d.stay_date
            """)
    List<Hold> held(long orderId);

    @Update("""
            UPDATE order_capacity_day SET status = #{next}
            WHERE order_id = #{orderId} AND capacity_day_id = #{dayId} AND status = 'HELD'
            """)
    int settle(long orderId, long dayId, String next);
}
