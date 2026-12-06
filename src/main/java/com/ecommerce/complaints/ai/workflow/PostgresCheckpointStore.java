package com.ecommerce.complaints.ai.workflow;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.agent.ResumeState;
import org.springframework.ai.agent.RunIdentification;
import org.springframework.ai.agent.checkpoint.CheckpointStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class PostgresCheckpointStore implements CheckpointStore {

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @PostConstruct
    void initSchema() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS agent_checkpoints (
                    session_id VARCHAR(255) NOT NULL,
                    run_id VARCHAR(255) NOT NULL,
                    state_json JSONB NOT NULL,
                    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (session_id, run_id)
                )
                """);
    }

    @Override
    public void save(RunIdentification runId, ResumeState snapshot) {
        String json = jsonMapper.writerFor(ResumeState.class).writeValueAsString(snapshot);
        jdbcTemplate.update("""
                INSERT INTO agent_checkpoints (session_id, run_id, state_json, updated_at)
                VALUES (?, ?, ?::jsonb, CURRENT_TIMESTAMP)
                ON CONFLICT (session_id, run_id)
                DO UPDATE SET state_json = EXCLUDED.state_json, updated_at = CURRENT_TIMESTAMP
                """, runId.sessionId(), runId.runId(), json);
    }

    @Override
    public @Nullable ResumeState getLatestSnapshot(RunIdentification runId) {
        List<String> rows = jdbcTemplate.query(
                "SELECT state_json::text FROM agent_checkpoints WHERE session_id = ? AND run_id = ?",
                (rs, rowNum) -> rs.getString("state_json"),
                runId.sessionId(),
                runId.runId()
        );
        if (rows.isEmpty()) {
            return null;
        }
        return jsonMapper.readValue(rows.getFirst(), ResumeState.class);
    }

    @Override
    public void delete(RunIdentification runId) {
        jdbcTemplate.update(
                "DELETE FROM agent_checkpoints WHERE session_id = ? AND run_id = ?",
                runId.sessionId(),
                runId.runId()
        );
    }
}
