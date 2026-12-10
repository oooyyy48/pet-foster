package com.pawneighbors.foster.institution.mapper;

import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CapacityReminderMapper {
    @Select("""
            SELECT DISTINCT i.time_zone FROM service_package s
            JOIN institution i ON i.id = s.institution_id
            JOIN account a ON a.id = i.owner_account_id
            WHERE s.status = 'ACTIVE' AND s.archived_at IS NULL AND i.status = 'APPROVED' AND a.status = 'ACTIVE'
            """)
    List<String> activeTimeZones();

    @Select("""
            SELECT s.id AS serviceId, s.name AS serviceName, i.owner_account_id AS ownerAccountId,
                   i.name AS institutionName, COUNT(d.id) AS bookableDays
            FROM service_package s
            JOIN institution i ON i.id = s.institution_id
            JOIN account a ON a.id = i.owner_account_id
            LEFT JOIN service_capacity_day d
              ON d.service_id = s.id AND d.stay_date >= #{from} AND d.stay_date < #{to}
                 AND d.capacity > d.reserved
            WHERE s.status = 'ACTIVE' AND s.archived_at IS NULL AND i.status = 'APPROVED' AND a.status = 'ACTIVE'
              AND i.time_zone = #{timeZone}
            GROUP BY s.id, s.name, i.owner_account_id, i.name
            HAVING bookableDays < #{threshold}
            """)
    List<ReminderRow> reminders(String timeZone, LocalDate from, LocalDate to, int threshold);

    record ReminderRow(long serviceId, String serviceName, long ownerAccountId, String institutionName,
                       int bookableDays) {
    }
}
