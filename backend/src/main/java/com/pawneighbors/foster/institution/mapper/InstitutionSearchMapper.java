package com.pawneighbors.foster.institution.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.common.model.StayRange;
import com.pawneighbors.foster.institution.dto.request.InstitutionSearchRequest;
import com.pawneighbors.foster.institution.entity.InstitutionEntity;
import com.pawneighbors.foster.institution.entity.InstitutionSearchRow;
import com.pawneighbors.foster.institution.entity.ServicePackageEntity;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface InstitutionSearchMapper {
    String APPROVED_ACTIVE = "i.status = 'APPROVED' AND a.role = 'INSTITUTION' AND a.status = 'ACTIVE'";
    String ACTIVE_PACKAGE = "s.status = 'ACTIVE' AND s.archived_at IS NULL AND s.nightly_price > 0";

    IPage<InstitutionSearchRow> search(IPage<InstitutionSearchRow> page, InstitutionSearchRequest query,
                                       StayRange range, String keywordPattern, List<String> excludedZones);

    @Select("SELECT DISTINCT time_zone FROM institution WHERE status = 'APPROVED'")
    List<String> activeTimeZones();

    @Select("""
            SELECT i.id, i.owner_account_id, i.name, i.description, i.city_code, i.address,
                   i.longitude, i.latitude, i.coordinate_system, i.time_zone, CAST(i.opening_hours AS CHAR) AS opening_hours,
                   i.contact_name, i.contact_phone, i.status, i.rating_avg, i.rating_count
            FROM institution i JOIN account a ON a.id = i.owner_account_id
            WHERE i.id = #{id} AND
            """ + APPROVED_ACTIVE)
    InstitutionEntity publicInstitution(long id);

    @Select("""
            SELECT s.id, s.institution_id, s.name, s.pet_species, s.nightly_price,
                   s.default_capacity, s.description, s.status, s.archived_at, CAST(s.cancellation_rule_override AS CHAR) AS cancellation_rule_override
            FROM service_package s
            JOIN institution i ON i.id = s.institution_id JOIN account a ON a.id = i.owner_account_id
            WHERE s.institution_id = #{institutionId} AND
            """ + APPROVED_ACTIVE + " AND " + ACTIVE_PACKAGE + " ORDER BY s.nightly_price, s.id")
    List<ServicePackageEntity> publicPackages(long institutionId);

    @Select("""
            SELECT s.id, s.institution_id, s.name, s.pet_species, s.nightly_price,
                   s.default_capacity, s.description, s.status, s.archived_at, CAST(s.cancellation_rule_override AS CHAR) AS cancellation_rule_override
            FROM service_package s
            JOIN institution i ON i.id = s.institution_id JOIN account a ON a.id = i.owner_account_id
            WHERE s.id = #{id} AND
            """ + APPROVED_ACTIVE + " AND " + ACTIVE_PACKAGE)
    ServicePackageEntity publicPackage(long id);
}
