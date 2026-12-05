-- MySQL 8.0.16+。已有数据库先应用 001，再运行本脚本。
USE pet_foster;

DROP PROCEDURE IF EXISTS apply_password_recovery;
DELIMITER $$
CREATE PROCEDURE apply_password_recovery()
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'security_question') THEN
        ALTER TABLE account ADD security_question VARCHAR(160);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'security_answer_hash') THEN
        ALTER TABLE account ADD security_answer_hash VARCHAR(255);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'recovery_failed_attempts') THEN
        ALTER TABLE account ADD recovery_failed_attempts INT NOT NULL DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'recovery_window_until') THEN
        ALTER TABLE account ADD recovery_window_until DATETIME(3);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'password_reset_required') THEN
        ALTER TABLE account ADD password_reset_required BOOLEAN NOT NULL DEFAULT FALSE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'credential_version') THEN
        ALTER TABLE account ADD credential_version BIGINT NOT NULL DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.statistics
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND index_name = 'ix_account_role_email') THEN
        ALTER TABLE account ADD KEY ix_account_role_email (role, email);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.statistics
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND index_name = 'ix_account_role_nickname') THEN
        ALTER TABLE account ADD KEY ix_account_role_nickname (role, nickname);
    END IF;
END$$
DELIMITER ;
CALL apply_password_recovery();
DROP PROCEDURE apply_password_recovery;

CREATE TABLE IF NOT EXISTS password_reset_request (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    account_id BIGINT NOT NULL,
    status VARCHAR(16) COLLATE utf8mb4_bin NOT NULL DEFAULT 'PENDING',
    requested_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    decided_at DATETIME(3),
    decided_by BIGINT,
    pending_account_id BIGINT GENERATED ALWAYS AS (IF(status = 'PENDING', account_id, NULL)) STORED,
    UNIQUE KEY uk_password_reset_pending (pending_account_id),
    KEY ix_password_reset_queue (status, id),
    CONSTRAINT fk_password_reset_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT fk_password_reset_admin FOREIGN KEY (decided_by) REFERENCES account (id),
    CONSTRAINT ck_password_reset_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

