-- MySQL 8.0.16+。升级已有的 pet_foster 库，在 mysql 客户端执行本文件。
USE pet_foster;

SET @migration_sql = IF(
    EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'nickname'),
    'DO 0',
    'ALTER TABLE account ADD COLUMN nickname VARCHAR(80) AFTER phone'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'account' AND column_name = 'email'),
    'DO 0',
    'ALTER TABLE account ADD COLUMN email VARCHAR(254) AFTER nickname'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @legacy_nickname = EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'customer_profile' AND column_name = 'nickname'
);
SET @migration_sql = IF(
    @legacy_nickname,
    'UPDATE account AS a JOIN customer_profile AS p ON p.account_id = a.id
     SET a.nickname = p.nickname, a.updated_at = a.updated_at WHERE a.nickname IS NULL',
    'DO 0'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

-- 只有旧列的昵称均已写入相应账号时才移除旧列。
SET @migration_sql = IF(
    @legacy_nickname,
    'SELECT EXISTS (SELECT 1 FROM customer_profile AS p LEFT JOIN account AS a ON a.id = p.account_id
                    WHERE a.id IS NULL OR NOT (CAST(a.nickname AS BINARY) <=> CAST(p.nickname AS BINARY)))
     INTO @unmigrated_nickname',
    'SET @unmigrated_nickname = FALSE'
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;

SET @migration_sql = IF(
    @legacy_nickname AND NOT @unmigrated_nickname,
    'ALTER TABLE customer_profile DROP COLUMN nickname',
    IF(@unmigrated_nickname,
       'SELECT ''Nickname migration incomplete: resolve conflicting values and run again.'' AS migration_warning',
       'DO 0')
);
PREPARE migration_statement FROM @migration_sql;
EXECUTE migration_statement;
DEALLOCATE PREPARE migration_statement;
