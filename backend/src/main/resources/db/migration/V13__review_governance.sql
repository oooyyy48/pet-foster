-- 评价治理：下架状态、机构举报与管理员处理。
-- 公开评价只读取 VISIBLE 记录，隐藏/恢复时重算机构评分。

ALTER TABLE review
    ADD COLUMN status VARCHAR(16) COLLATE utf8mb4_bin NOT NULL DEFAULT 'VISIBLE' AFTER content,
    ADD COLUMN hidden_reason VARCHAR(500) NULL AFTER status,
    ADD COLUMN hidden_by BIGINT NULL AFTER hidden_reason,
    ADD COLUMN hidden_at DATETIME(3) NULL AFTER hidden_by,
    ADD CONSTRAINT ck_review_status CHECK (status IN ('VISIBLE', 'HIDDEN')),
    ADD CONSTRAINT ck_review_hidden CHECK (
        (status = 'VISIBLE' AND hidden_reason IS NULL AND hidden_by IS NULL AND hidden_at IS NULL)
        OR (status = 'HIDDEN' AND hidden_reason IS NOT NULL AND hidden_by IS NOT NULL AND hidden_at IS NOT NULL)
    ),
    ADD CONSTRAINT fk_review_hidden_by FOREIGN KEY (hidden_by) REFERENCES account (id);

CREATE TABLE IF NOT EXISTS review_report (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    review_id BIGINT NOT NULL,
    reporter_account_id BIGINT NOT NULL,
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(16) COLLATE utf8mb4_bin NOT NULL DEFAULT 'PENDING',
    pending_review_id BIGINT GENERATED ALWAYS AS (
        CASE WHEN status = 'PENDING' THEN review_id ELSE NULL END
    ) STORED,
    handler_id BIGINT,
    handled_at DATETIME(3),
    decision_note VARCHAR(500),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_review_report_pending (pending_review_id, reporter_account_id),
    KEY ix_review_report_queue (status, created_at, id),
    KEY ix_review_report_review (review_id, status, id),
    CONSTRAINT fk_review_report_review FOREIGN KEY (review_id) REFERENCES review (id),
    CONSTRAINT fk_review_report_reporter FOREIGN KEY (reporter_account_id) REFERENCES account (id),
    CONSTRAINT fk_review_report_handler FOREIGN KEY (handler_id) REFERENCES account (id),
    CONSTRAINT ck_review_report_status CHECK (status IN ('PENDING', 'ACCEPTED', 'DISMISSED')),
    CONSTRAINT ck_review_report_decision CHECK (
        (status = 'PENDING' AND handler_id IS NULL AND handled_at IS NULL AND decision_note IS NULL)
        OR (status IN ('ACCEPTED', 'DISMISSED') AND handler_id IS NOT NULL AND handled_at IS NOT NULL
            AND handled_at >= created_at AND decision_note IS NOT NULL)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
