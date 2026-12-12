package com.pawneighbors.foster.institution.mapper;

import com.pawneighbors.foster.institution.dto.request.InstitutionProfileRequest;
import com.pawneighbors.foster.institution.dto.request.InstitutionLocationRequest;
import com.pawneighbors.foster.institution.entity.InstitutionEntity;
import com.pawneighbors.foster.institution.model.InstitutionStatus;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface InstitutionMapper {
    String FIELDS = """
            id, owner_account_id, name, description, city_code, address, longitude, latitude, coordinate_system, time_zone,
            contact_name, contact_phone, CAST(opening_hours AS CHAR) AS opening_hours, status, rating_avg, rating_count
            """;

    @Select("SELECT " + FIELDS + " FROM institution WHERE owner_account_id = #{owner}")
    InstitutionEntity findOwned(long owner);

    @Select("SELECT " + FIELDS + " FROM institution WHERE owner_account_id = #{owner} FOR UPDATE")
    InstitutionEntity lockOwned(long owner);

    @Select("SELECT " + FIELDS + " FROM institution WHERE id = #{id} FOR UPDATE")
    InstitutionEntity lockById(long id);

    @Select("SELECT " + FIELDS + " FROM institution WHERE id = #{id}")
    InstitutionEntity findById(long id);

    @Insert("""
            INSERT INTO institution (owner_account_id, name, description, city_code, address, longitude, latitude,
                                     coordinate_system, time_zone, contact_name, contact_phone, opening_hours)
            VALUES (#{owner}, #{p.name}, #{p.description}, #{p.cityCode}, #{p.address}, #{p.longitude}, #{p.latitude},
                    'GCJ02', #{p.timeZone}, #{p.contactName}, #{p.contactPhone}, CAST(#{hours} AS JSON))
            """)
    int insert(long owner, InstitutionProfileRequest p, String hours);

    @Update("""
            UPDATE institution SET name = #{p.name}, description = #{p.description}, city_code = #{p.cityCode},
                   address = #{p.address}, longitude = #{p.longitude}, latitude = #{p.latitude},
                   coordinate_system = 'GCJ02', time_zone = #{p.timeZone},
                   contact_name = #{p.contactName}, contact_phone = #{p.contactPhone}, opening_hours = CAST(#{hours} AS JSON)
            WHERE id = #{id}
            """)
    int updateOnboardingProfile(long id, InstitutionProfileRequest p, String hours);

    @Update("""
            UPDATE institution SET name = #{p.name}, description = #{p.description},
                   contact_name = #{p.contactName}, contact_phone = #{p.contactPhone}, opening_hours = CAST(#{hours} AS JSON)
            WHERE id = #{id}
            """)
    int updateProfile(long id, InstitutionProfileRequest p, String hours);

    @Update("""
            UPDATE institution SET city_code = #{p.cityCode}, address = #{p.address}, longitude = #{p.longitude},
                   latitude = #{p.latitude}, coordinate_system = 'GCJ02' WHERE id = #{id}
            """)
    int updateLocation(long id, InstitutionLocationRequest p);

    @Update("UPDATE institution SET rating_sum = rating_sum + #{stars}, rating_count = rating_count + 1 WHERE id = #{id}")
    int addRating(long id, int stars);

    @Update("""
            UPDATE institution i
            LEFT JOIN (
                SELECT o.institution_id AS institution_id, COUNT(*) AS review_count,
                       COALESCE(SUM(r.stars), 0) AS review_sum
                FROM review r JOIN foster_order o ON o.id = r.order_id
                WHERE r.status = 'VISIBLE' AND o.institution_id = #{id}
                GROUP BY o.institution_id
            ) x ON x.institution_id = i.id
            SET i.rating_count = COALESCE(x.review_count, 0),
                i.rating_sum = COALESCE(x.review_sum, 0)
            WHERE i.id = #{id}
            """)
    int recalculateRating(long id);

    @Update("UPDATE institution SET status = #{status} WHERE id = #{id}")
    int updateStatus(long id, InstitutionStatus status);

    @Select("""
            SELECT m.file_id FROM institution_media m JOIN media_file f ON f.id = m.file_id
            WHERE m.institution_id = #{id} AND f.status = 'READY'
            ORDER BY m.sort_order, m.id
            """)
    List<Long> mediaIds(long id);

    @Delete("DELETE FROM institution_media WHERE institution_id = #{id}")
    int removeMedia(long id);

    @Insert("INSERT INTO institution_media (institution_id, file_id, sort_order) VALUES (#{id}, #{fileId}, #{position})")
    int addMedia(long id, long fileId, int position);
}
