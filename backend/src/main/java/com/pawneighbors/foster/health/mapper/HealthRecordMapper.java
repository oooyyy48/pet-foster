package com.pawneighbors.foster.health.mapper;

import com.pawneighbors.foster.health.dto.HealthRecordRequest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface HealthRecordMapper {
    String FIELDS = """
            id, record_date, appetite_status, energy_status, stool_status, note, is_abnormal AS abnormal, created_at
            """;

    record Row(long id, LocalDate recordDate, String appetiteStatus, String energyStatus, String stoolStatus,
               String note, boolean abnormal, LocalDateTime createdAt) {
    }

    record Attachment(long fileId, String mimeType) {
    }

    @Select("SELECT " + FIELDS + " FROM health_record WHERE order_id = #{order} ORDER BY record_date DESC, id DESC")
    List<Row> list(long order);

    @Select("SELECT " + FIELDS + " FROM health_record WHERE id = #{id}")
    Row find(long id);

    @Select("SELECT EXISTS (SELECT 1 FROM health_record WHERE order_id = #{order} AND record_date = #{date})")
    boolean exists(long order, LocalDate date);

    @Insert("""
            INSERT INTO health_record (order_id, record_date, appetite_status, energy_status, stool_status,
                                       note, is_abnormal, submitted_by)
            VALUES (#{order}, #{request.recordDate}, #{request.appetiteStatus}, #{request.energyStatus}, #{request.stoolStatus},
                    #{request.note}, #{request.abnormal}, #{actor})
            """)
    int insert(long order, long actor, HealthRecordRequest request);

    @Select("SELECT EXISTS (SELECT 1 FROM health_record_media WHERE file_id = #{fileId})")
    boolean isAttached(long fileId);

    @Insert("INSERT INTO health_record_media (health_record_id, file_id, sort_order) VALUES (#{record}, #{file}, #{position})")
    int attach(long record, long file, int position);

    @Select("""
            SELECT f.id AS file_id, f.mime_type FROM health_record_media m JOIN media_file f ON f.id = m.file_id
            WHERE m.health_record_id = #{record} AND f.status = 'READY' ORDER BY m.sort_order, m.id
            """)
    List<Attachment> attachments(long record);
}
