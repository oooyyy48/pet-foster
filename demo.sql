-- 仅在本地演示库执行。先执行 init.sql。
-- 在同一 mysql 会话中设置以下三个变量，值为各演示账号独立的 BCrypt 哈希。
-- @demo_admin_password_hash、@demo_institution_password_hash、@demo_customer_password_hash
-- 示例手机号分别为 19900009001、19900009002、19900009003。
-- 批处理导入遇到错误应停止，避免使用 mysql --force。
SET NAMES utf8mb4;
SET SESSION time_zone = '+00:00';
USE pet_foster;

CREATE TEMPORARY TABLE demo_account_input (
    phone VARCHAR(32) COLLATE utf8mb4_bin PRIMARY KEY,
    nickname VARCHAR(80) NOT NULL,
    password_hash VARCHAR(255) COLLATE utf8mb4_bin NOT NULL,
    role VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    CHECK (REGEXP_LIKE(password_hash, '^[$]2[aby][$](0[4-9]|[12][0-9]|3[01])[$][./A-Za-z0-9]{53}$', 'c'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

INSERT INTO demo_account_input (phone, nickname, password_hash, role) VALUES
    ('19900009001', '寄养演示管理员', @demo_admin_password_hash, 'ADMIN'),
    ('19900009002', '寄养演示机构', @demo_institution_password_hash, 'INSTITUTION'),
    ('19900009003', '寄养演示用户', @demo_customer_password_hash, 'CUSTOMER');

START TRANSACTION;

-- 可重复导入，已存在的账号和业务数据由后台页面维护。
INSERT INTO account (phone, nickname, password_hash, role)
SELECT phone, nickname, password_hash, role FROM demo_account_input ORDER BY phone
ON DUPLICATE KEY UPDATE phone = account.phone;

-- 只使用角色和已提交哈希都匹配的账号，避免向碰巧同号的账号授权。
SELECT MAX(CASE WHEN a.role = 'ADMIN' THEN a.id END),
       MAX(CASE WHEN a.role = 'INSTITUTION' THEN a.id END),
       MAX(CASE WHEN a.role = 'CUSTOMER' THEN a.id END)
INTO @demo_admin_id, @demo_institution_owner_id, @demo_customer_id
FROM account AS a
JOIN demo_account_input AS i ON i.phone = a.phone AND i.role = a.role
WHERE CAST(a.password_hash AS BINARY) = CAST(i.password_hash AS BINARY) AND a.status = 'ACTIVE';

INSERT INTO admin_permission (account_id, permission_code)
SELECT @demo_admin_id, permissions.code
FROM (SELECT 'ASSISTANT_MESSAGE_READ' AS code UNION ALL SELECT 'ORDER_EXCEPTIONS'
      UNION ALL SELECT 'REFUND_REVIEW' UNION ALL SELECT 'INSTITUTION_REVIEW'
      UNION ALL SELECT 'COMPLAINT_RESOLUTION' UNION ALL SELECT 'WITHDRAWAL_REVIEW') permissions
WHERE @demo_admin_id IS NOT NULL
ON DUPLICATE KEY UPDATE permission_code = admin_permission.permission_code;

INSERT INTO customer_profile (account_id)
SELECT @demo_customer_id WHERE @demo_customer_id IS NOT NULL
ON DUPLICATE KEY UPDATE account_id = customer_profile.account_id;

INSERT INTO wallet_account (account_id)
SELECT @demo_customer_id WHERE @demo_customer_id IS NOT NULL
ON DUPLICATE KEY UPDATE account_id = wallet_account.account_id;

-- 待审机构用于验收从后台审核到下单的完整流程。
INSERT INTO institution (
    owner_account_id, name, description, city_code, address,
    longitude, latitude, coordinate_system, time_zone, contact_name, contact_phone, opening_hours
)
SELECT @demo_institution_owner_id, '爪邻宠物寄养', '课程演示机构', '310100', '上海市演示路 9 号',
       121.478224, 31.228474, 'GCJ02', 'Asia/Shanghai', '演示联系人', '19900009002',
       JSON_OBJECT('MON', '09:00-18:00', 'TUE', '09:00-18:00', 'WED', '09:00-18:00',
                   'THU', '09:00-18:00', 'FRI', '09:00-18:00', 'SAT', '09:00-18:00', 'SUN', '09:00-18:00')
WHERE @demo_institution_owner_id IS NOT NULL
ON DUPLICATE KEY UPDATE owner_account_id = institution.owner_account_id;

SET @demo_institution_id = (
    SELECT id FROM institution WHERE owner_account_id = @demo_institution_owner_id
);

INSERT INTO institution_review (institution_id, submission_no, submitted_by, profile_snapshot)
SELECT i.id, 1, i.owner_account_id,
       JSON_OBJECT('name', i.name, 'description', i.description, 'cityCode', i.city_code,
                   'address', i.address, 'longitude', i.longitude, 'latitude', i.latitude, 'coordinateSystem', i.coordinate_system,
                   'timeZone', i.time_zone, 'contactName', i.contact_name,
                   'contactPhone', i.contact_phone, 'openingHours', i.opening_hours)
FROM institution AS i
WHERE i.id = @demo_institution_id AND i.status = 'PENDING'
  AND NOT EXISTS (SELECT 1 FROM institution_review AS r WHERE r.institution_id = i.id);

INSERT INTO service_package (institution_id, name, pet_species, nightly_price, default_capacity, description)
SELECT @demo_institution_id, '猫咪寄养', 'CAT', 88.00, 3, '每日喂养与健康记录'
WHERE @demo_institution_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM service_package WHERE institution_id = @demo_institution_id AND name = '猫咪寄养'
  );

SET @demo_service_id = (
    SELECT MIN(id) FROM service_package WHERE institution_id = @demo_institution_id AND name = '猫咪寄养'
);

-- 使用固定偏移换算上海当地日期，便于在未导入时区表的 MySQL 中运行。
INSERT INTO service_capacity_day (service_id, stay_date, capacity)
WITH RECURSIVE days AS (
    SELECT DATE(DATE_ADD(UTC_TIMESTAMP(), INTERVAL 8 HOUR)) AS stay_date, 1 AS day_number
    UNION ALL
    SELECT DATE_ADD(stay_date, INTERVAL 1 DAY), day_number + 1
    FROM days WHERE day_number < 30
)
SELECT s.id, days.stay_date, s.default_capacity
FROM days JOIN service_package AS s ON s.id = @demo_service_id
WHERE s.archived_at IS NULL
  AND NOT EXISTS (
      SELECT 1 FROM service_capacity_day AS c WHERE c.service_id = s.id AND c.stay_date = days.stay_date
  );

INSERT INTO pet (owner_account_id, name, species, breed, weight_kg)
SELECT @demo_customer_id, '团子', 'CAT', '中华田园猫', 4.20
WHERE @demo_customer_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM pet WHERE owner_account_id = @demo_customer_id AND name = '团子');

INSERT INTO assistant_knowledge (category, question, answer, keywords, edited_by)
SELECT '寄养准备', '入住需要准备什么？',
       '请提前与机构确认疫苗记录、常用食物和特殊照护要求，并在预计入住当天按约定时间办理入住。',
       '入住,疫苗,食物', @demo_admin_id
WHERE @demo_admin_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM assistant_knowledge WHERE category = '寄养准备' AND question = '入住需要准备什么？'
  );

COMMIT;
DROP TEMPORARY TABLE demo_account_input;

SELECT @demo_admin_id AS admin_id, @demo_institution_id AS institution_id, @demo_customer_id AS customer_id;
SET @demo_admin_password_hash = NULL, @demo_institution_password_hash = NULL, @demo_customer_password_hash = NULL;
