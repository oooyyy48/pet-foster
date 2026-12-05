package com.pawneighbors.foster.institution.mapper;

import com.pawneighbors.foster.media.entity.MediaFile;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface PublicInstitutionMediaMapper {
    @Select("""
            SELECT f.id, f.relative_path, f.mime_type, f.size_bytes, f.purpose, f.uploaded_by
            FROM institution_media m
            JOIN institution i ON i.id = m.institution_id
            JOIN account a ON a.id = i.owner_account_id
            JOIN media_file f ON f.id = m.file_id
            WHERE m.institution_id = #{institutionId} AND m.file_id = #{fileId}
              AND f.purpose = 'INSTITUTION_ENVIRONMENT' AND f.status = 'READY'
              AND f.uploaded_by = i.owner_account_id AND
            """ + InstitutionSearchMapper.APPROVED_ACTIVE)
    MediaFile findPublic(long institutionId, long fileId);
}
