package com.pawneighbors.foster.assistant.checkpoint;

import com.pawneighbors.foster.assistant.client.AssistantProperties;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.Instant;
import javax.sql.DataSource;
import org.bsc.langgraph4j.checkpoint.CreateOption;
import org.bsc.langgraph4j.checkpoint.MysqlSaver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AssistantCheckpoints {
    private final DataSource dataSource;
    private final JdbcTemplate jdbc;
    private final AssistantProperties properties;
    private MysqlSaver saver;

    public AssistantCheckpoints(DataSource dataSource, JdbcTemplate jdbc, AssistantProperties properties) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
        this.properties = properties;
    }

    public synchronized MysqlSaver saver() {
        if (saver == null) {
            var option = properties.checkpointCreateTables() ? CreateOption.CREATE_IF_NOT_EXISTS : CreateOption.CREATE_NONE;
            saver = MysqlSaver.builder().dataSource(dataSource).createOption(option).build();
        }
        return saver;
    }

    public boolean healthy() {
        try {
            saver();
            jdbc.queryForList("SELECT state_data FROM LANGRAPH4J_CHECKPOINT WHERE 1 = 0");
            jdbc.queryForList("SELECT thread_name FROM LANGRAPH4J_THREAD WHERE 1 = 0");
            return true;
        } catch (RuntimeException failure) {
            return false;
        }
    }

    // MysqlSaver.release() marks a thread released. Removing the thread also deletes its checkpoint JSON via the saver FK.
    public void pruneCompletedTurn(long conversation) {
        jdbc.update("DELETE FROM LANGRAPH4J_THREAD WHERE thread_name = ?", Long.toString(conversation));
    }

    public void purgeClosed(Instant cutoff) {
        var names = jdbc.queryForList("""
                SELECT t.thread_name FROM assistant_conversation c
                JOIN LANGRAPH4J_THREAD t ON t.thread_name = CAST(c.id AS CHAR)
                WHERE c.status = 'CLOSED' AND c.updated_at <= ?
                ORDER BY c.updated_at, c.id LIMIT 100
                """, String.class, LocalDateTime.ofInstant(cutoff, ZoneOffset.UTC));
        for (String name : names) {
            jdbc.update("DELETE FROM LANGRAPH4J_THREAD WHERE thread_name = ?", name);
        }
    }
}
