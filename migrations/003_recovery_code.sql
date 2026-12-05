-- Apply after 002_password_recovery.sql. Legacy recovery endpoints are retired by the application.
USE pet_foster;

DROP PROCEDURE IF EXISTS apply_recovery_code;
DELIMITER $$
CREATE PROCEDURE apply_recovery_code()
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'recovery_code_hash') THEN
        ALTER TABLE account ADD recovery_code_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin,
            ADD UNIQUE KEY uk_account_recovery_code (recovery_code_hash);
        UPDATE account SET recovery_failed_attempts = 0, recovery_window_until = NULL;
    END IF;
END$$
DELIMITER ;
CALL apply_recovery_code();
DROP PROCEDURE apply_recovery_code;
