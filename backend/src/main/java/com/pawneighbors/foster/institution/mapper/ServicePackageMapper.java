package com.pawneighbors.foster.institution.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.institution.dto.request.ServicePackageRequest;
import com.pawneighbors.foster.institution.entity.ServicePackageEntity;
import com.pawneighbors.foster.institution.model.ServiceStatus;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ServicePackageMapper {
    String FIELDS = "id, institution_id, name, pet_species, nightly_price, default_capacity, description, status, archived_at, CAST(cancellation_rule_override AS CHAR) AS cancellation_rule_override";
    String OWNED = " WHERE id = #{id} AND institution_id = #{institutionId} AND archived_at IS NULL";

    @Select("SELECT " + FIELDS + " FROM service_package" + OWNED)
    ServicePackageEntity findOwned(long institutionId, long id);

    @Select("SELECT " + FIELDS + " FROM service_package" + OWNED + " FOR UPDATE")
    ServicePackageEntity lockOwned(long institutionId, long id);

    @Select("SELECT " + FIELDS + " FROM service_package WHERE institution_id = #{institutionId} AND archived_at IS NULL ORDER BY id DESC")
    IPage<ServicePackageEntity> list(IPage<ServicePackageEntity> page, long institutionId);

    @Insert("""
            INSERT INTO service_package (institution_id, name, pet_species, nightly_price, default_capacity, description)
            VALUES (#{institutionId}, #{p.name}, #{p.petSpecies}, #{p.nightlyPrice}, #{p.defaultCapacity}, #{p.description})
            """)
    int insert(long institutionId, ServicePackageRequest p);

    @Update("""
            UPDATE service_package SET name = #{p.name}, pet_species = #{p.petSpecies}, nightly_price = #{p.nightlyPrice},
                   default_capacity = #{p.defaultCapacity}, description = #{p.description}
            WHERE id = #{id}
            """)
    int update(long id, ServicePackageRequest p);

    @Update("UPDATE service_package SET status = #{status} WHERE id = #{id}")
    int changeStatus(long id, ServiceStatus status);
}
