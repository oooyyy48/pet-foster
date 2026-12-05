ALTER TABLE assistant_run_log
    ADD COLUMN answer_source VARCHAR(32) COLLATE utf8mb4_bin NULL,
    ADD COLUMN knowledge_id BIGINT NULL,
    ADD COLUMN knowledge_updated_at DATETIME(3) NULL,
    ADD COLUMN action_type VARCHAR(32) COLLATE utf8mb4_bin NULL,
    ADD COLUMN action_order_id BIGINT NULL,
    ADD COLUMN model_called_at DATETIME(3) NULL,
    ADD KEY ix_assistant_run_finished (finished_at, id),
    ADD KEY ix_assistant_run_model_call (model_id, model_called_at, id);

CREATE TABLE assistant_feedback (
    run_id BIGINT NOT NULL PRIMARY KEY,
    rating VARCHAR(16) COLLATE utf8mb4_bin NOT NULL,
    reason VARCHAR(32) COLLATE utf8mb4_bin NULL,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    CONSTRAINT fk_assistant_feedback_run FOREIGN KEY (run_id) REFERENCES assistant_run_log (id),
    CONSTRAINT ck_assistant_feedback CHECK (
        (rating = 'HELPFUL' AND reason IS NULL)
        OR (rating = 'NOT_HELPFUL' AND (reason IS NULL OR reason IN ('OFF_TOPIC', 'MISSING_ENTRY', 'INACCURATE')))
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
