package com.pawneighbors.foster.media.mapper;

import com.pawneighbors.foster.media.entity.MediaFile;
import com.pawneighbors.foster.media.model.MediaPurpose;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MediaFileMapper {
    String FIELDS = "id, relative_path, mime_type, size_bytes, purpose, uploaded_by";
    String UNBOUND = """
            NOT EXISTS (SELECT 1 FROM customer_profile p WHERE p.avatar_file_id = media_file.id)
            AND NOT EXISTS (SELECT 1 FROM pet p WHERE p.photo_file_id = media_file.id)
            AND NOT EXISTS (SELECT 1 FROM institution_document d WHERE d.file_id = media_file.id)
            AND NOT EXISTS (SELECT 1 FROM institution_media m WHERE m.file_id = media_file.id)
            AND NOT EXISTS (SELECT 1 FROM health_record_media h WHERE h.file_id = media_file.id)
            AND NOT EXISTS (SELECT 1 FROM chat_message_media cm WHERE cm.file_id = media_file.id)
            AND NOT EXISTS (SELECT 1 FROM service_package_media sm WHERE sm.file_id = media_file.id)
            """;

    @Select("""
        SELECT EXISTS(SELECT 1 FROM chat_message_media f JOIN order_message m ON f.message_id=m.id
        JOIN chat_channel h ON h.id=m.channel_id JOIN chat_conversation c ON c.id=h.conversation_id
        JOIN institution i ON i.id=c.institution_id
        WHERE f.file_id=#{file} AND m.recalled_at IS NULL
          AND (c.customer_id=#{viewer} OR i.owner_account_id=#{viewer} OR i.id=#{staff,jdbcType=BIGINT}))
        """)
    boolean visibleChatImage(long file,long viewer,Long staff);

    @Select("""
            SELECT id FROM media_file
            WHERE (status = 'PENDING_DELETE'
                   OR (status = 'READY' AND created_at < TIMESTAMPADD(SECOND, -#{ttl}, CURRENT_TIMESTAMP(3))))
              AND updated_at <= CURRENT_TIMESTAMP(3) AND
            """ + UNBOUND + " ORDER BY updated_at, id LIMIT 100")
    List<Long> cleanupCandidates(long ttl);

    @Select("SELECT " + FIELDS
            + " FROM media_file WHERE id = #{id} AND updated_at <= CURRENT_TIMESTAMP(3)"
            + " AND (status = 'PENDING_DELETE' OR (status = 'READY' AND created_at < TIMESTAMPADD(SECOND, -#{ttl}, CURRENT_TIMESTAMP(3))))"
            + " FOR UPDATE")
    MediaFile lockForCleanup(long id, long ttl);

    @Select("SELECT COUNT(*) = 1 FROM media_file WHERE id = #{id} AND " + UNBOUND)
    boolean isUnbound(long id);

    @Update("UPDATE media_file SET status = 'PENDING_DELETE', updated_at = TIMESTAMPADD(SECOND, 60, CURRENT_TIMESTAMP(3)) WHERE id = #{id}")
    int markDeleting(long id);

    @Delete("DELETE FROM media_file WHERE id = #{id} AND status = 'PENDING_DELETE'")
    int deletePending(long id);

    @Select("""
            SELECT EXISTS (
                SELECT 1 FROM health_record_media m
                JOIN health_record h ON h.id = m.health_record_id
                JOIN foster_order o ON o.id = h.order_id
                WHERE m.file_id = #{id} AND o.customer_account_id = #{customer}
            )
            """)
    boolean belongsToCustomerHealthRecord(long id, long customer);

    @Select("""
            SELECT EXISTS (
                SELECT 1 FROM pet p
                JOIN foster_order o ON o.pet_id = p.id
                JOIN institution i ON i.id = o.institution_id
                WHERE p.photo_file_id = #{id} AND (#{admin} OR i.owner_account_id = #{viewer})
            )
            """)
    boolean belongsToVisibleOrder(long id, long viewer, boolean admin);

    @Select("""
            SELECT EXISTS (
                SELECT 1 FROM pet p JOIN foster_order o ON o.pet_id = p.id
                WHERE p.photo_file_id = #{id} AND o.institution_id = #{institution}
            )
            """)
    boolean belongsToInstitutionPet(long id, long institution);

    @Select("""
            SELECT EXISTS (
                SELECT 1 FROM health_record_media m
                JOIN health_record h ON h.id = m.health_record_id
                JOIN foster_order o ON o.id = h.order_id
                JOIN institution i ON i.id = o.institution_id
                WHERE m.file_id = #{id} AND (i.id = #{institution,jdbcType=BIGINT} OR i.owner_account_id = #{actor})
            )
            """)
    boolean belongsToInstitutionHealthRecord(long id, Long institution, long actor);

    @Insert("""
            INSERT INTO media_file (relative_path, mime_type, size_bytes, purpose, uploaded_by)
            VALUES (#{path}, #{mime}, #{size}, #{purpose}, #{owner})
            """)
    int insert(String path, String mime, long size, MediaPurpose purpose, long owner);

    @Select("SELECT " + FIELDS + " FROM media_file WHERE id = #{id} AND status = 'READY'")
    MediaFile find(long id);

    @Select("SELECT " + FIELDS + " FROM media_file WHERE id = #{id} AND status = 'READY' FOR UPDATE")
    MediaFile lockReady(long id);

    @Select("""
            SELECT EXISTS (
                SELECT 1 FROM institution_document d
                JOIN institution_review r ON r.id = d.institution_review_id
                JOIN institution i ON i.id = r.institution_id
                WHERE d.file_id = #{id} AND i.owner_account_id = #{owner}
            )
            """)
    boolean isSubmittedDocument(long id, long owner);
}
