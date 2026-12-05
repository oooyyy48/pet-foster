package com.pawneighbors.foster.account.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.account.dto.request.PetRequest;
import com.pawneighbors.foster.account.entity.PetEntity;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface PetMapper {
    String FIELDS = "id, name, species, breed, weight_kg, birth_date, vaccination_notes, special_care_notes, archived_at, photo_file_id";

    @Select("SELECT " + FIELDS + " FROM pet WHERE id = #{id} AND owner_account_id = #{owner}")
    PetEntity findOwned(long id, long owner);

    @Select("SELECT " + FIELDS + " FROM pet WHERE id = #{id} AND owner_account_id = #{owner} FOR UPDATE")
    PetEntity lockOwned(long id, long owner);

    @Select("<script>SELECT " + FIELDS + " FROM pet WHERE owner_account_id = #{owner} "
            + "<if test='!includeArchived'> AND archived_at IS NULL</if> ORDER BY id DESC</script>")
    IPage<PetEntity> list(IPage<PetEntity> page, long owner, boolean includeArchived);

    @Insert("""
            INSERT INTO pet (owner_account_id, name, species, breed, weight_kg, birth_date, vaccination_notes,
                             special_care_notes, photo_file_id)
            VALUES (#{owner}, #{pet.name}, #{pet.species}, #{pet.breed}, #{pet.weightKg}, #{pet.birthDate},
                    #{pet.vaccinationNotes}, #{pet.specialCareNotes}, #{pet.photoFileId})
            """)
    int insert(long owner, PetRequest pet);

    @Update("""
            UPDATE pet SET name = #{pet.name}, species = #{pet.species}, breed = #{pet.breed}, weight_kg = #{pet.weightKg},
                           birth_date = #{pet.birthDate}, vaccination_notes = #{pet.vaccinationNotes},
                           special_care_notes = #{pet.specialCareNotes},
                           photo_file_id = COALESCE(#{pet.photoFileId}, photo_file_id)
            WHERE id = #{id} AND owner_account_id = #{owner} AND archived_at IS NULL
            """)
    int update(long id, long owner, PetRequest pet);

    @Update("UPDATE pet SET archived_at = #{now} WHERE id = #{id} AND owner_account_id = #{owner} AND archived_at IS NULL")
    int archive(long id, long owner, LocalDateTime now);
}
