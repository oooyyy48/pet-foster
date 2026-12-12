package com.pawneighbors.foster.community.mapper;

import com.pawneighbors.foster.community.model.ReviewReportStatus;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ReviewReportMapper {
    @Insert("""
            INSERT INTO review_report (review_id, reporter_account_id, reason)
            VALUES (#{reviewId}, #{reporter}, #{reason})
            """)
    int insert(long reviewId, long reporter, String reason);

    @Select("""
            SELECT id FROM review_report
            WHERE review_id = #{reviewId} AND reporter_account_id = #{reporter} AND status = 'PENDING'
            """)
    Long findPendingId(long reviewId, long reporter);

    @Update("""
            UPDATE review_report SET status = #{status}, handler_id = #{handler},
                   handled_at = CURRENT_TIMESTAMP(3), decision_note = #{note}
            WHERE review_id = #{reviewId} AND status = 'PENDING'
            """)
    int resolvePendingForReview(long reviewId, ReviewReportStatus status, long handler, String note);
}
