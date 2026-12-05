package com.pawneighbors.foster.assistant.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pawneighbors.foster.assistant.model.AssistantTypes.*;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AssistantRunMapper {
    String FIELDS = """
            id, conversation_id, request_id, graph_run_id, intent, branch, model_id, status,
            started_at, finished_at, duration_ms, failure_category, error_summary, answer_source,
            knowledge_id, knowledge_updated_at, action_type, action_order_id, model_called_at
            """;

    @Insert("""
            INSERT INTO assistant_run_log (conversation_id, request_id, graph_run_id, intent, branch)
            VALUES (#{conversation}, #{request}, #{identity}, #{intent}, #{branch})
            """)
    int create(long conversation, String request, String identity, Intent intent, String branch);

    @Select("SELECT " + FIELDS + " FROM assistant_run_log WHERE id = #{id}")
    Run find(long id);

    @Select("SELECT " + FIELDS + " FROM assistant_run_log WHERE id = #{id} FOR UPDATE")
    Run lock(long id);

    @Select("SELECT " + FIELDS + " FROM assistant_run_log WHERE conversation_id = #{conversation} AND request_id = #{request}")
    Run findRequest(long conversation, String request);

    @Select("""
            SELECT EXISTS (SELECT 1 FROM assistant_run_log WHERE conversation_id = #{conversation} AND status = 'RUNNING')
            """)
    boolean running(long conversation);

    @Select("""
            SELECT COUNT(*) FROM assistant_conversation c JOIN assistant_run_log r ON r.conversation_id = c.id
            WHERE c.customer_account_id = #{customer} AND r.started_at >= CURRENT_TIMESTAMP(3) - INTERVAL 1 MINUTE
            """)
    long recentCount(long customer);

    @Select("SELECT " + FIELDS + " FROM assistant_run_log WHERE status = 'RUNNING' AND started_at <= #{before} ORDER BY started_at, id LIMIT 50")
    List<Run> interrupted(LocalDateTime before);

    @Update("""
            UPDATE assistant_run_log SET intent = #{outcome.intent}, branch = #{outcome.branch}, model_id = #{outcome.modelId}, status = #{status},
                finished_at = CURRENT_TIMESTAMP(3), duration_ms = TIMESTAMPDIFF(MICROSECOND, started_at, CURRENT_TIMESTAMP(3)) DIV 1000,
                failure_category = #{outcome.failure}, error_summary = #{summary}, answer_source = #{outcome.answerSource},
                knowledge_id = #{outcome.knowledgeId}, knowledge_updated_at = #{outcome.knowledgeUpdatedAt},
                action_type = #{outcome.actionType}, action_order_id = #{outcome.actionOrderId}, model_called_at = #{outcome.modelCalledAt}
            WHERE id = #{id} AND status = 'RUNNING'
            """)
    int finish(long id, Outcome outcome, RunStatus status, String summary);

    @Select("SELECT " + FIELDS + " FROM assistant_run_log WHERE model_id = #{model} AND model_called_at IS NOT NULL "
            + "ORDER BY model_called_at DESC, id DESC LIMIT 1")
    Run latestModelRun(String model);

    @Select("""
            SELECT branch, answer_source, failure_category, COUNT(*) AS total FROM assistant_run_log
            WHERE finished_at >= #{from} AND finished_at <= #{to}
            GROUP BY branch, answer_source, failure_category
            ORDER BY branch, answer_source, failure_category
            """)
    List<RunCount> counts(LocalDateTime from, LocalDateTime to);

    @Select("""
            <script>
            SELECT
            """ + FIELDS + """
            FROM assistant_run_log WHERE 1=1
            <if test="conversation != null">AND conversation_id = #{conversation}</if>
            <if test="intent != null">AND intent = #{intent}</if>
            <if test="status != null">AND status = #{status}</if>
            <if test="from != null">AND started_at &gt;= #{from}</if>
            <if test="to != null">AND started_at &lt; #{to}</if>
            ORDER BY started_at DESC, id DESC
            </script>
            """)
    IPage<Run> adminList(IPage<Run> page, Long conversation, Intent intent, RunStatus status, LocalDateTime from, LocalDateTime to);
}
