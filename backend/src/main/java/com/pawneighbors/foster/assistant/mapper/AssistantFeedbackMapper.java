package com.pawneighbors.foster.assistant.mapper;

import com.pawneighbors.foster.assistant.model.AssistantTypes.Feedback;
import com.pawneighbors.foster.assistant.model.AssistantTypes.FeedbackCount;
import com.pawneighbors.foster.assistant.model.AssistantTypes.FeedbackRating;
import com.pawneighbors.foster.assistant.model.AssistantTypes.FeedbackReason;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AssistantFeedbackMapper {
    @Insert("""
            INSERT INTO assistant_feedback (run_id, rating, reason) VALUES (#{runId}, #{rating}, #{reason})
            ON DUPLICATE KEY UPDATE rating = #{rating}, reason = #{reason}
            """)
    void save(long runId, FeedbackRating rating, FeedbackReason reason);

    @Select("SELECT rating, reason FROM assistant_feedback WHERE run_id = #{runId}")
    Feedback find(long runId);

    @Select("""
            SELECT r.branch, r.knowledge_id, f.rating, f.reason, COUNT(*) AS total
            FROM assistant_feedback f JOIN assistant_run_log r ON r.id = f.run_id
            WHERE f.updated_at >= #{from} AND f.updated_at <= #{to}
            GROUP BY r.branch, r.knowledge_id, f.rating, f.reason
            ORDER BY total DESC, r.branch, r.knowledge_id, f.rating, f.reason LIMIT 100
            """)
    List<FeedbackCount> counts(LocalDateTime from, LocalDateTime to);
}
