package com.pawneighbors.foster.institution.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.institution.dto.request.ServicePackageRequest;
import com.pawneighbors.foster.institution.entity.ServicePackageEntity;
import com.pawneighbors.foster.institution.model.ServiceStatus;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ServicePackageMapper {
    String FIELDS = "id, institution_id, name, pet_species, nightly_price, default_capacity, description, status, archived_at, CAST(cancellation_rule_override AS CHAR) AS cancellation_rule_override";
    String TABLE = " FROM service_package";
    String OWNED = " WHERE id = #{id} AND institution_id = #{institutionId} AND archived_at IS NULL";
    String ARCHIVED = " WHERE id = #{id} AND institution_id = #{institutionId} AND archived_at IS NOT NULL";

    @Select("SELECT " + FIELDS + TABLE + OWNED)
    ServicePackageEntity findOwned(long institutionId, long id);

    @Select("SELECT " + FIELDS + TABLE + OWNED + " FOR UPDATE")
    ServicePackageEntity lockOwned(long institutionId, long id);

    @Select("SELECT " + FIELDS + TABLE + ARCHIVED)
    ServicePackageEntity findArchived(long institutionId, long id);

    @Select("SELECT " + FIELDS + TABLE + ARCHIVED + " FOR UPDATE")
    ServicePackageEntity lockArchived(long institutionId, long id);

    @Select("SELECT " + FIELDS + TABLE + " WHERE institution_id = #{institutionId} AND archived_at IS NULL ORDER BY id DESC")
    IPage<ServicePackageEntity> list(IPage<ServicePackageEntity> page, long institutionId);

    @Select("SELECT " + FIELDS + TABLE + " WHERE institution_id = #{institutionId} AND archived_at IS NOT NULL ORDER BY id DESC")
    IPage<ServicePackageEntity> listArchived(IPage<ServicePackageEntity> page, long institutionId);

    @Insert("""
            INSERT INTO service_package (institution_id, name, pet_species, nightly_price, default_capacity, description,
                                         cancellation_rule_override)
            VALUES (#{institutionId}, #{p.name}, #{p.petSpecies}, #{p.nightlyPrice}, #{p.defaultCapacity}, #{p.description},
                    CAST(#{rule,jdbcType=VARCHAR} AS JSON))
            """)
    int insert(long institutionId, ServicePackageRequest p, String rule);

    @Update("""
            UPDATE service_package SET name = #{p.name}, pet_species = #{p.petSpecies}, nightly_price = #{p.nightlyPrice},
                   default_capacity = #{p.defaultCapacity}, description = #{p.description},
                   cancellation_rule_override = CAST(#{rule,jdbcType=VARCHAR} AS JSON)
            WHERE id = #{id}
            """)
    int update(long id, ServicePackageRequest p, String rule);

    @Update("UPDATE service_package SET status = #{status} WHERE id = #{id}")
    int changeStatus(long id, ServiceStatus status);

    @Update("""
            UPDATE service_package SET status = 'INACTIVE', archived_at = UTC_TIMESTAMP(3)
            WHERE id = #{id} AND institution_id = #{institutionId} AND archived_at IS NULL
            """)
    int archive(long institutionId, long id);

    @Update("""
            UPDATE service_package SET archived_at = NULL
            WHERE id = #{id} AND institution_id = #{institutionId} AND archived_at IS NOT NULL
            """)
    int restore(long institutionId, long id);

    @Select("""
            SELECT COUNT(*) FROM foster_order
            WHERE service_id = #{serviceId}
              AND status IN ('PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'CONFIRMED', 'CHECKED_IN', 'REFUND_PENDING')
            """)
    int countOpenOrders(long serviceId);

    @Select("""
            SELECT COUNT(*) FROM service_capacity_day
            WHERE service_id = #{serviceId} AND stay_date >= #{from} AND stay_date < #{to} AND capacity > reserved
            """)
    int countBookableDays(long serviceId, LocalDate from, LocalDate to);

    @Select("""
            <script>
            SELECT service_id AS serviceId, COUNT(*) AS bookableDays
            FROM service_capacity_day
            WHERE service_id IN
            <foreach collection="serviceIds" item="serviceId" open="(" separator="," close=")">#{serviceId}</foreach>
              AND stay_date &gt;= #{from} AND stay_date &lt; #{to} AND capacity &gt; reserved
            GROUP BY service_id
            </script>
            """)
    List<CoverageRow> coverage(List<Long> serviceIds, LocalDate from, LocalDate to);

    record CoverageRow(long serviceId, long bookableDays) {
    }
}
