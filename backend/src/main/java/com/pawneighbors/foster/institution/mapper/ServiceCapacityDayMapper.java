package com.pawneighbors.foster.institution.mapper;

import com.pawneighbors.foster.common.model.StayRange;
import com.pawneighbors.foster.institution.entity.CapacityDayEntity;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ServiceCapacityDayMapper {
    String SELECT_RANGE = """
            SELECT id, stay_date, capacity, reserved FROM service_capacity_day
            WHERE service_id = #{serviceId} AND stay_date >= #{range.checkIn} AND stay_date < #{range.checkOut}
            ORDER BY stay_date
            """;

    @Select(SELECT_RANGE)
    List<CapacityDayEntity> findRange(long serviceId, StayRange range);

    @Select(SELECT_RANGE + " FOR UPDATE")
    List<CapacityDayEntity> lockRange(long serviceId, StayRange range);

    @Insert("INSERT INTO service_capacity_day (service_id, stay_date, capacity) VALUES (#{serviceId}, #{date}, #{capacity})")
    int open(long serviceId, LocalDate date, int capacity);

    @Update("""
            UPDATE service_capacity_day SET reserved = reserved + 1
            WHERE id = #{id} AND reserved < capacity
            """)
    int hold(long id);

    @Update("""
            UPDATE service_capacity_day SET reserved = reserved - 1
            WHERE id = #{id} AND reserved > 0
            """)
    int release(long id);

    @Update("UPDATE service_capacity_day SET capacity = #{capacity} WHERE service_id = #{serviceId} AND stay_date = #{date}")
    int changeCapacity(long serviceId, LocalDate date, int capacity);
}
