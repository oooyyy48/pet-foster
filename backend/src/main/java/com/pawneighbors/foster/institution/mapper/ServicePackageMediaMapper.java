package com.pawneighbors.foster.institution.mapper;

import com.pawneighbors.foster.media.entity.MediaFile;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ServicePackageMediaMapper {
    @Select("""
            <script>
            SELECT service_id AS serviceId, file_id AS fileId, category, sort_order AS sortOrder
            FROM service_package_media
            WHERE service_id IN
            <foreach collection="serviceIds" item="serviceId" open="(" separator="," close=")">#{serviceId}</foreach>
            ORDER BY service_id, category, sort_order, id
            </script>
            """)
    List<MediaLink> findByServiceIds(@Param("serviceIds") List<Long> serviceIds);

    @Select("SELECT service_id FROM service_package_media WHERE file_id = #{fileId}")
    Long attachedServiceId(long fileId);

    @Delete("DELETE FROM service_package_media WHERE service_id = #{serviceId}")
    int remove(long serviceId);

    @Insert("""
            INSERT INTO service_package_media (service_id, file_id, category, sort_order)
            VALUES (#{serviceId}, #{fileId}, #{category}, #{sortOrder})
            """)
    int insert(long serviceId, long fileId, String category, int sortOrder);

    @Select("""
            SELECT f.id, f.relative_path, f.mime_type, f.size_bytes, f.purpose, f.uploaded_by
            FROM service_package_media m
            JOIN service_package s ON s.id = m.service_id
            JOIN institution i ON i.id = s.institution_id
            JOIN account a ON a.id = i.owner_account_id
            JOIN media_file f ON f.id = m.file_id
            WHERE m.service_id = #{serviceId} AND m.file_id = #{fileId}
              AND f.purpose = 'SERVICE_PACKAGE_IMAGE' AND f.status = 'READY'
              AND f.uploaded_by = i.owner_account_id AND
            """ + InstitutionSearchMapper.APPROVED_ACTIVE + " AND " + InstitutionSearchMapper.ACTIVE_PACKAGE)
    MediaFile findPublic(long serviceId, long fileId);

    record MediaLink(long serviceId, long fileId, String category, int sortOrder) {
    }
}
