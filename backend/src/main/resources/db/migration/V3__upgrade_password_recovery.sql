-- Preserve credential versions, approved resets and any previously issued recovery codes.
DROP PROCEDURE IF EXISTS flyway_v3_upgrade_password_recovery;
DELIMITER $$
CREATE PROCEDURE flyway_v3_upgrade_password_recovery()
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'recovery_failed_attempts') THEN
        ALTER TABLE account ADD COLUMN recovery_failed_attempts INT NOT NULL DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'recovery_window_until') THEN
        ALTER TABLE account ADD COLUMN recovery_window_until DATETIME(3);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'password_reset_required') THEN
        ALTER TABLE account ADD COLUMN password_reset_required BOOLEAN NOT NULL DEFAULT FALSE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'credential_version') THEN
        ALTER TABLE account ADD COLUMN credential_version BIGINT NOT NULL DEFAULT 0;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'recovery_code_hash') THEN
        UPDATE account SET recovery_failed_attempts = 0, recovery_window_until = NULL, updated_at = updated_at
        WHERE recovery_failed_attempts <> 0 OR recovery_window_until IS NOT NULL;
        ALTER TABLE account ADD COLUMN recovery_code_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.statistics
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND index_name = 'uk_account_recovery_code') THEN
        ALTER TABLE account ADD UNIQUE KEY uk_account_recovery_code (recovery_code_hash);
    END IF;
END$$
DELIMITER ;
CALL flyway_v3_upgrade_password_recovery();
DROP PROCEDURE flyway_v3_upgrade_password_recovery;
