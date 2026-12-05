-- A schema baselined at V1 may still store nicknames on customer_profile.
DROP PROCEDURE IF EXISTS flyway_v2_upgrade_account_profile;
DELIMITER $$
CREATE PROCEDURE flyway_v2_upgrade_account_profile()
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'nickname') THEN
        ALTER TABLE account ADD COLUMN nickname VARCHAR(80) AFTER phone;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'email') THEN
        ALTER TABLE account ADD COLUMN email VARCHAR(254) AFTER nickname;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = DATABASE() AND table_name = 'customer_profile' AND column_name = 'nickname') THEN
        IF EXISTS (SELECT 1 FROM customer_profile p LEFT JOIN account a ON a.id = p.account_id
                   WHERE a.id IS NULL OR (a.nickname IS NOT NULL
                         AND NOT (CAST(a.nickname AS BINARY) <=> CAST(p.nickname AS BINARY)))) THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Nickname migration conflict: reconcile account.nickname and customer_profile.nickname';
        END IF;

        UPDATE account a JOIN customer_profile p ON p.account_id = a.id
        SET a.nickname = p.nickname, a.updated_at = a.updated_at
        WHERE a.nickname IS NULL AND p.nickname IS NOT NULL;
        ALTER TABLE customer_profile DROP COLUMN nickname;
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
CALL flyway_v2_upgrade_account_profile();
DROP PROCEDURE flyway_v2_upgrade_account_profile;
