package com.pawneighbors.foster.institution.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.institution.entity.InstitutionDocument;
import com.pawneighbors.foster.institution.entity.InstitutionReviewEntity;
import com.pawneighbors.foster.institution.model.InstitutionStatus;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface InstitutionReviewMapper {
    String FIELDS = """
            id, institution_id, submission_no, submitted_by, submitted_at, CAST(profile_snapshot AS CHAR) AS profile_snapshot,
            status, reviewer_id, reviewed_at, review_note, review_type, CAST(previous_location AS CHAR) AS previous_location
            """;

    @Select("SELECT " + FIELDS + " FROM institution_review WHERE id = #{id}")
    InstitutionReviewEntity find(long id);

    @Select("SELECT " + FIELDS + " FROM institution_review WHERE id = #{id} FOR UPDATE")
    InstitutionReviewEntity lock(long id);

    @Select("SELECT " + FIELDS + " FROM institution_review WHERE institution_id = #{institutionId}"
            + " AND review_type = 'LOCATION_CHANGE' ORDER BY submission_no DESC LIMIT 1")
    InstitutionReviewEntity latestLocationChange(long institutionId);

    @Select("SELECT " + FIELDS + " FROM institution_review WHERE institution_id = #{institutionId}"
            + " AND review_type = 'ONBOARDING' AND submission_no < #{submissionNo} ORDER BY submission_no DESC LIMIT 1")
    InstitutionReviewEntity previousOnboarding(long institutionId, int submissionNo);

    @Select("""
            SELECT EXISTS(SELECT 1 FROM foster_order WHERE institution_id = #{institutionId}
                AND status IN ('PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'CONFIRMED', 'CHECKED_IN', 'REFUND_PENDING'))
            """)
    boolean hasOpenOrders(long institutionId);

    @Select("SELECT " + FIELDS + " FROM institution_review WHERE institution_id = #{institutionId} ORDER BY submission_no DESC")
    IPage<InstitutionReviewEntity> history(IPage<InstitutionReviewEntity> page, long institutionId);

    @Select("SELECT " + FIELDS + " FROM institution_review WHERE status = #{status} ORDER BY submitted_at, id")
    IPage<InstitutionReviewEntity> queue(IPage<InstitutionReviewEntity> page, InstitutionStatus status);

    @Select("SELECT COALESCE(MAX(submission_no), 0) + 1 FROM institution_review WHERE institution_id = #{institutionId}")
    int nextNumber(long institutionId);

    @Insert("""
            INSERT INTO institution_review (institution_id, submission_no, submitted_by, profile_snapshot)
            VALUES (#{institutionId}, #{sequence}, #{actorId}, CAST(#{snapshot} AS JSON))
            """)
    int insert(long institutionId, int sequence, long actorId, String snapshot);

    @Insert("""
            INSERT INTO institution_review (institution_id, submission_no, submitted_by, profile_snapshot, review_type, previous_location)
            VALUES (#{institutionId}, #{sequence}, #{actorId}, CAST(#{snapshot} AS JSON), 'LOCATION_CHANGE', CAST(#{previous} AS JSON))
            """)
    int insertLocationChange(long institutionId, int sequence, long actorId, String snapshot, String previous);

    @Insert("""
            INSERT INTO institution_document (institution_review_id, document_type, file_id)
            VALUES (#{reviewId}, #{type}, #{fileId})
            """)
    int addDocument(long reviewId, String type, long fileId);

    @Select("SELECT file_id, document_type FROM institution_document WHERE institution_review_id = #{reviewId} ORDER BY id")
    List<InstitutionDocument> documents(long reviewId);

    @Update("""
            UPDATE institution_review SET status = #{status}, reviewer_id = #{adminId},
                   reviewed_at = CURRENT_TIMESTAMP(3), review_note = #{note}
            WHERE id = #{reviewId} AND status = 'PENDING'
            """)
    int decide(long reviewId, long adminId, InstitutionStatus status, String note);
}
