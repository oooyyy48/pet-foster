-- MySQL 8.0.16+。在 mysql 客户端中通过 SOURCE init.sql 执行。
-- 应用连接也须使用 UTC。寄养日期由应用按订单中的 IANA 时区解释。
-- LangGraph4j checkpoint 表由选定版本的 MySQL saver 初始化。
SET NAMES utf8mb4;
SET SESSION time_zone = '+00:00';

CREATE DATABASE IF NOT EXISTS pet_foster
    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE pet_foster;

-- 账号、配置与审计
CREATE TABLE IF NOT EXISTS account (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    phone VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    nickname VARCHAR(80),
    email VARCHAR(254),
    password_hash VARCHAR(255) NOT NULL,
    recovery_code_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin,
    recovery_failed_attempts INT NOT NULL DEFAULT 0,
    recovery_window_until DATETIME(3),
    password_reset_required BOOLEAN NOT NULL DEFAULT FALSE,
    credential_version BIGINT NOT NULL DEFAULT 0,
    role VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL DEFAULT 'ACTIVE',
    last_login_at DATETIME(3),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_account_phone (phone),
    UNIQUE KEY uk_account_recovery_code (recovery_code_hash),
    KEY ix_account_role_email (role, email),
    KEY ix_account_role_nickname (role, nickname),
    KEY ix_account_role_status (role, status, id),
    CONSTRAINT ck_account_role CHECK (role IN ('CUSTOMER', 'INSTITUTION', 'ADMIN')),
    CONSTRAINT ck_account_status CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS platform_setting (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    setting_key VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    setting_value JSON NOT NULL,
    version INT NOT NULL DEFAULT 1,
    updated_by BIGINT,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_platform_setting_key (setting_key),
    CONSTRAINT fk_setting_editor FOREIGN KEY (updated_by) REFERENCES account (id),
    CONSTRAINT ck_setting_version CHECK (version >= 1)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS admin_permission (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    account_id BIGINT NOT NULL,
    permission_code VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_admin_permission (account_id, permission_code),
    CONSTRAINT fk_permission_account FOREIGN KEY (account_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS admin_audit_log (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    admin_account_id BIGINT NOT NULL,
    action VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    resource_type VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    resource_id BIGINT NOT NULL,
    reason TEXT NOT NULL,
    change_summary JSON,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_audit_actor_time (admin_account_id, created_at, id),
    KEY ix_audit_resource_time (resource_type, resource_id, created_at, id),
    CONSTRAINT fk_audit_admin FOREIGN KEY (admin_account_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- 机构、宠物、资质与套餐
CREATE TABLE IF NOT EXISTS media_file (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    relative_path VARCHAR(512) COLLATE utf8mb4_bin NOT NULL,
    mime_type VARCHAR(128) NOT NULL,
    size_bytes BIGINT NOT NULL,
    purpose VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    uploaded_by BIGINT NOT NULL,
    status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL DEFAULT 'READY',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_media_relative_path (relative_path),
    KEY ix_media_cleanup (status, created_at, id),
    CONSTRAINT fk_media_uploader FOREIGN KEY (uploaded_by) REFERENCES account (id),
    CONSTRAINT ck_media_size CHECK (size_bytes > 0),
    CONSTRAINT ck_media_purpose CHECK (purpose IN ('AVATAR', 'INSTITUTION_ENVIRONMENT', 'INSTITUTION_DOCUMENT', 'HEALTH_RECORD')),
    CONSTRAINT ck_media_status CHECK (status IN ('READY', 'PENDING_DELETE'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS customer_profile (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    account_id BIGINT NOT NULL,
    avatar_file_id BIGINT,
    contact_preference VARCHAR(64),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_profile_account (account_id),
    CONSTRAINT fk_profile_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT fk_profile_avatar FOREIGN KEY (avatar_file_id) REFERENCES media_file (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS institution (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_account_id BIGINT NOT NULL,
    name VARCHAR(120) NOT NULL,
    description TEXT NOT NULL,
    city_code VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    address VARCHAR(255) NOT NULL,
    longitude DECIMAL(9,6) NOT NULL,
    latitude DECIMAL(9,6) NOT NULL,
    time_zone VARCHAR(64) NOT NULL,
    contact_name VARCHAR(80) NOT NULL,
    contact_phone VARCHAR(32) NOT NULL,
    opening_hours JSON NOT NULL,
    status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL DEFAULT 'PENDING',
    rating_sum INT NOT NULL DEFAULT 0,
    rating_count INT NOT NULL DEFAULT 0,
    rating_avg DECIMAL(3,2) GENERATED ALWAYS AS (
        CASE WHEN rating_count = 0 THEN 0.00 ELSE ROUND(rating_sum / rating_count, 2) END
    ) STORED,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_institution_owner (owner_account_id),
    KEY ix_institution_search (status, city_code, rating_avg, id),
    CONSTRAINT fk_institution_owner FOREIGN KEY (owner_account_id) REFERENCES account (id),
    CONSTRAINT ck_institution_coordinates CHECK (longitude BETWEEN -180 AND 180 AND latitude BETWEEN -90 AND 90),
    CONSTRAINT ck_institution_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_institution_rating CHECK (rating_count >= 0 AND rating_sum BETWEEN rating_count AND 5 * rating_count)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS institution_review (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    institution_id BIGINT NOT NULL,
    submission_no INT NOT NULL,
    submitted_by BIGINT NOT NULL,
    submitted_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    profile_snapshot JSON NOT NULL,
    status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL DEFAULT 'PENDING',
    reviewer_id BIGINT,
    reviewed_at DATETIME(3),
    review_note TEXT,
    pending_institution_id BIGINT GENERATED ALWAYS AS (
        CASE WHEN status = 'PENDING' THEN institution_id ELSE NULL END
    ) STORED,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_institution_submission (institution_id, submission_no),
    UNIQUE KEY uk_institution_pending_review (pending_institution_id),
    KEY ix_institution_review_queue (status, submitted_at, id),
    CONSTRAINT fk_inst_review_institution FOREIGN KEY (institution_id) REFERENCES institution (id),
    CONSTRAINT fk_inst_review_submitter FOREIGN KEY (submitted_by) REFERENCES account (id),
    CONSTRAINT fk_inst_review_reviewer FOREIGN KEY (reviewer_id) REFERENCES account (id),
    CONSTRAINT ck_inst_review_number CHECK (submission_no >= 1),
    CONSTRAINT ck_inst_review_decision CHECK (
        (status = 'PENDING' AND reviewer_id IS NULL AND reviewed_at IS NULL AND review_note IS NULL)
        OR (status IN ('APPROVED', 'REJECTED') AND reviewer_id IS NOT NULL
            AND reviewed_at IS NOT NULL AND reviewed_at >= submitted_at AND review_note IS NOT NULL)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS institution_document (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    institution_review_id BIGINT NOT NULL,
    document_type VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    file_id BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_institution_document (institution_review_id, document_type, file_id),
    CONSTRAINT fk_document_review FOREIGN KEY (institution_review_id) REFERENCES institution_review (id),
    CONSTRAINT fk_document_file FOREIGN KEY (file_id) REFERENCES media_file (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS institution_media (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    institution_id BIGINT NOT NULL,
    file_id BIGINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_institution_media (institution_id, file_id),
    KEY ix_institution_media_display (institution_id, sort_order, id),
    CONSTRAINT fk_institution_media_owner FOREIGN KEY (institution_id) REFERENCES institution (id),
    CONSTRAINT fk_institution_media_file FOREIGN KEY (file_id) REFERENCES media_file (id),
    CONSTRAINT ck_institution_media_sort CHECK (sort_order >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS pet (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_account_id BIGINT NOT NULL,
    name VARCHAR(80) NOT NULL,
    species VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    breed VARCHAR(80),
    weight_kg DECIMAL(6,2),
    birth_date DATE,
    vaccination_notes TEXT,
    special_care_notes TEXT,
    archived_at DATETIME(3),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_pet_id_owner (id, owner_account_id),
    KEY ix_pet_owner (owner_account_id, archived_at, id),
    CONSTRAINT fk_pet_owner FOREIGN KEY (owner_account_id) REFERENCES account (id),
    CONSTRAINT ck_pet_weight CHECK (weight_kg > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS service_package (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    institution_id BIGINT NOT NULL,
    name VARCHAR(120) NOT NULL,
    pet_species VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    nightly_price DECIMAL(10,2) NOT NULL,
    default_capacity INT NOT NULL,
    description TEXT NOT NULL,
    cancellation_rule_override JSON,
    status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL DEFAULT 'INACTIVE',
    archived_at DATETIME(3),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_service_id_institution (id, institution_id),
    KEY ix_service_public (institution_id, status, pet_species, nightly_price, id),
    CONSTRAINT fk_service_institution FOREIGN KEY (institution_id) REFERENCES institution (id),
    CONSTRAINT ck_service_price CHECK (nightly_price >= 0 AND (status <> 'ACTIVE' OR nightly_price > 0)),
    CONSTRAINT ck_service_capacity CHECK (default_capacity >= 0),
    CONSTRAINT ck_service_status CHECK (status IN ('ACTIVE', 'INACTIVE') AND (archived_at IS NULL OR status = 'INACTIVE'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS service_capacity_day (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    service_id BIGINT NOT NULL,
    stay_date DATE NOT NULL,
    capacity INT NOT NULL,
    reserved INT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_service_capacity_date (service_id, stay_date),
    CONSTRAINT fk_capacity_service FOREIGN KEY (service_id) REFERENCES service_package (id),
    CONSTRAINT ck_capacity_reserved CHECK (reserved BETWEEN 0 AND capacity)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- 预约、状态历史与账务。跨表状态转换由应用在同一事务内执行。
CREATE TABLE IF NOT EXISTS foster_order (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_no VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    customer_account_id BIGINT NOT NULL,
    institution_id BIGINT NOT NULL,
    service_id BIGINT NOT NULL,
    pet_id BIGINT NOT NULL,
    create_request_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    check_in_date DATE NOT NULL,
    check_out_date DATE NOT NULL,
    stay_time_zone VARCHAR(64) NOT NULL,
    pet_count INT NOT NULL DEFAULT 1,
    nights INT NOT NULL,
    service_name_snapshot VARCHAR(120) NOT NULL,
    nightly_price_snapshot DECIMAL(10,2) NOT NULL,
    total_amount DECIMAL(10,2) NOT NULL,
    cancellation_rule_snapshot JSON NOT NULL,
    status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL DEFAULT 'PENDING_CONFIRMATION',
    pay_deadline_at DATETIME(3),
    paid_at DATETIME(3),
    checked_in_at DATETIME(3),
    checked_out_at DATETIME(3),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_order_number (order_no),
    UNIQUE KEY uk_order_customer_request (customer_account_id, create_request_id),
    UNIQUE KEY uk_order_id_customer (id, customer_account_id),
    KEY ix_order_customer_time (customer_account_id, created_at, id),
    KEY ix_order_customer_status_time (customer_account_id, status, created_at, id),
    KEY ix_order_institution_time (institution_id, created_at, id),
    KEY ix_order_institution_status_time (institution_id, status, created_at, id),
    KEY ix_order_admin_status_time (status, created_at, id),
    KEY ix_order_payment_due (status, pay_deadline_at, id),
    KEY ix_order_institution_check_in (institution_id, check_in_date, status, id),
    KEY ix_order_institution_check_out (institution_id, check_out_date, status, id),
    CONSTRAINT fk_order_customer FOREIGN KEY (customer_account_id) REFERENCES account (id),
    CONSTRAINT fk_order_institution FOREIGN KEY (institution_id) REFERENCES institution (id),
    CONSTRAINT fk_order_pet_owner FOREIGN KEY (pet_id, customer_account_id) REFERENCES pet (id, owner_account_id),
    CONSTRAINT fk_order_service_institution FOREIGN KEY (service_id, institution_id) REFERENCES service_package (id, institution_id),
    CONSTRAINT ck_order_dates CHECK (check_out_date > check_in_date AND nights = DATEDIFF(check_out_date, check_in_date)),
    CONSTRAINT ck_order_amount CHECK (
        pet_count = 1 AND nightly_price_snapshot > 0 AND total_amount = nightly_price_snapshot * pet_count * nights
    ),
    CONSTRAINT ck_order_status CHECK (status IN (
        'PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'CONFIRMED', 'CHECKED_IN', 'COMPLETED',
        'REJECTED', 'CANCELLED', 'REFUND_PENDING', 'REFUNDED'
    )),
    CONSTRAINT ck_order_payment_dates CHECK (
        (status <> 'AWAITING_PAYMENT' OR pay_deadline_at IS NOT NULL)
        AND ((status IN ('CONFIRMED', 'CHECKED_IN', 'COMPLETED', 'REFUND_PENDING', 'REFUNDED')) = (paid_at IS NOT NULL))
        AND (paid_at IS NULL OR (pay_deadline_at IS NOT NULL AND paid_at <= pay_deadline_at))
    ),
    CONSTRAINT ck_order_actual_dates CHECK (
        (checked_in_at IS NULL OR (paid_at IS NOT NULL AND checked_in_at >= paid_at))
        AND (checked_out_at IS NULL OR (checked_in_at IS NOT NULL AND checked_out_at >= checked_in_at))
        AND (status NOT IN ('CHECKED_IN', 'COMPLETED') OR checked_in_at IS NOT NULL)
        AND (status <> 'COMPLETED' OR checked_out_at IS NOT NULL)
        AND (status <> 'REFUNDED' OR checked_in_at IS NULL OR checked_out_at IS NOT NULL)
        AND (checked_out_at IS NULL OR status IN ('COMPLETED', 'REFUNDED'))
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS order_capacity_day (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    capacity_day_id BIGINT NOT NULL,
    quantity INT NOT NULL DEFAULT 1,
    status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL DEFAULT 'HELD',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_order_capacity_day (order_id, capacity_day_id),
    KEY ix_order_capacity_reconcile (capacity_day_id, status, order_id),
    CONSTRAINT fk_order_capacity_order FOREIGN KEY (order_id) REFERENCES foster_order (id),
    CONSTRAINT fk_order_capacity_day FOREIGN KEY (capacity_day_id) REFERENCES service_capacity_day (id),
    CONSTRAINT ck_order_capacity_quantity CHECK (quantity = 1),
    CONSTRAINT ck_order_capacity_status CHECK (status IN ('HELD', 'CONSUMED', 'RELEASED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS order_status_history (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    from_status VARCHAR(32) COLLATE utf8mb4_bin,
    to_status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    actor_type VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    actor_account_id BIGINT,
    reason_code VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    reason_text TEXT,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_order_status_history (order_id, created_at, id),
    CONSTRAINT fk_history_order FOREIGN KEY (order_id) REFERENCES foster_order (id),
    CONSTRAINT fk_history_actor FOREIGN KEY (actor_account_id) REFERENCES account (id),
    CONSTRAINT ck_history_actor CHECK (
        (actor_type = 'SYSTEM' AND actor_account_id IS NULL)
        OR (actor_type IN ('CUSTOMER', 'INSTITUTION', 'ADMIN') AND actor_account_id IS NOT NULL)
    ),
    CONSTRAINT ck_history_status CHECK (
        (from_status IS NULL AND to_status = 'PENDING_CONFIRMATION')
        OR (from_status IS NOT NULL AND from_status <> to_status AND from_status IN (
            'PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'CONFIRMED', 'CHECKED_IN', 'COMPLETED',
            'REJECTED', 'CANCELLED', 'REFUND_PENDING', 'REFUNDED'
        ) AND to_status IN (
            'PENDING_CONFIRMATION', 'AWAITING_PAYMENT', 'CONFIRMED', 'CHECKED_IN', 'COMPLETED',
            'REJECTED', 'CANCELLED', 'REFUND_PENDING', 'REFUNDED'
        ))
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS wallet_account (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    account_id BIGINT NOT NULL,
    balance DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_wallet_account (account_id),
    CONSTRAINT fk_wallet_owner FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT ck_wallet_balance CHECK (balance >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS refund_request (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    refund_no VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    order_id BIGINT NOT NULL,
    applicant_account_id BIGINT NOT NULL,
    request_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    reason TEXT NOT NULL,
    order_status_before VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    requested_amount DECIMAL(10,2) NOT NULL,
    calculation_snapshot JSON NOT NULL,
    approved_amount DECIMAL(10,2),
    status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL DEFAULT 'PENDING',
    reviewer_id BIGINT,
    reviewed_at DATETIME(3),
    review_note TEXT,
    blocking_order_id BIGINT GENERATED ALWAYS AS (
        CASE WHEN status IN ('PENDING', 'APPROVED') THEN order_id ELSE NULL END
    ) STORED,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_refund_number (refund_no),
    UNIQUE KEY uk_refund_order_request (order_id, request_id),
    UNIQUE KEY uk_refund_blocking_order (blocking_order_id),
    UNIQUE KEY uk_refund_id_order (id, order_id),
    KEY ix_refund_queue (status, created_at, id),
    CONSTRAINT fk_refund_order_customer FOREIGN KEY (order_id, applicant_account_id) REFERENCES foster_order (id, customer_account_id),
    CONSTRAINT fk_refund_reviewer FOREIGN KEY (reviewer_id) REFERENCES account (id),
    CONSTRAINT ck_refund_before_status CHECK (order_status_before IN ('CONFIRMED', 'CHECKED_IN')),
    CONSTRAINT ck_refund_amounts CHECK (requested_amount > 0 AND (approved_amount IS NULL OR approved_amount BETWEEN 0.01 AND requested_amount)),
    CONSTRAINT ck_refund_decision CHECK (
        (status = 'PENDING' AND reviewer_id IS NULL AND reviewed_at IS NULL AND review_note IS NULL AND approved_amount IS NULL)
        OR (status IN ('APPROVED', 'REJECTED') AND reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL
            AND reviewed_at >= created_at AND review_note IS NOT NULL AND ((status = 'APPROVED') = (approved_amount IS NOT NULL)))
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS wallet_ledger (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    wallet_account_id BIGINT NOT NULL,
    business_type VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    business_no VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    direction VARCHAR(8) COLLATE utf8mb4_bin NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    balance_after DECIMAL(10,2) NOT NULL,
    order_id BIGINT,
    refund_request_id BIGINT,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_ledger_business (business_type, business_no),
    UNIQUE KEY uk_ledger_order_type (order_id, business_type),
    KEY ix_ledger_wallet_time (wallet_account_id, created_at, id),
    KEY ix_ledger_type_time (business_type, created_at, id),
    CONSTRAINT fk_ledger_wallet FOREIGN KEY (wallet_account_id) REFERENCES wallet_account (id),
    CONSTRAINT fk_ledger_order FOREIGN KEY (order_id) REFERENCES foster_order (id),
    CONSTRAINT fk_ledger_refund_order FOREIGN KEY (refund_request_id, order_id) REFERENCES refund_request (id, order_id),
    CONSTRAINT ck_ledger_amount CHECK (amount > 0 AND balance_after >= 0),
    CONSTRAINT ck_ledger_business CHECK (
        (business_type = 'DEMO_TOPUP' AND direction = 'CREDIT' AND order_id IS NULL AND refund_request_id IS NULL)
        OR (business_type = 'ORDER_PAYMENT' AND direction = 'DEBIT' AND order_id IS NOT NULL AND refund_request_id IS NULL)
        OR (business_type = 'ORDER_REFUND' AND direction = 'CREDIT' AND order_id IS NOT NULL AND refund_request_id IS NOT NULL)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- 履约、评价与投诉
CREATE TABLE IF NOT EXISTS health_record (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    record_date DATE NOT NULL,
    appetite_status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    energy_status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    stool_status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    note TEXT,
    is_abnormal TINYINT NOT NULL DEFAULT 0,
    submitted_by BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_health_order_date (order_id, record_date),
    CONSTRAINT fk_health_order FOREIGN KEY (order_id) REFERENCES foster_order (id),
    CONSTRAINT fk_health_submitter FOREIGN KEY (submitted_by) REFERENCES account (id),
    CONSTRAINT ck_health_abnormal CHECK (is_abnormal IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS health_record_media (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    health_record_id BIGINT NOT NULL,
    file_id BIGINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_health_record_media (health_record_id, file_id),
    KEY ix_health_media_display (health_record_id, sort_order, id),
    CONSTRAINT fk_health_media_record FOREIGN KEY (health_record_id) REFERENCES health_record (id),
    CONSTRAINT fk_health_media_file FOREIGN KEY (file_id) REFERENCES media_file (id),
    CONSTRAINT ck_health_media_sort CHECK (sort_order >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS review (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    stars TINYINT NOT NULL,
    content TEXT NOT NULL,
    reply_text TEXT,
    replied_by BIGINT,
    replied_at DATETIME(3),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_review_order (order_id),
    CONSTRAINT fk_review_order FOREIGN KEY (order_id) REFERENCES foster_order (id),
    CONSTRAINT fk_review_replier FOREIGN KEY (replied_by) REFERENCES account (id),
    CONSTRAINT ck_review_stars CHECK (stars BETWEEN 1 AND 5),
    CONSTRAINT ck_review_reply CHECK (
        (reply_text IS NULL AND replied_by IS NULL AND replied_at IS NULL)
        OR (reply_text IS NOT NULL AND replied_by IS NOT NULL AND replied_at IS NOT NULL AND replied_at >= created_at)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS favorite (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    customer_account_id BIGINT NOT NULL,
    institution_id BIGINT NOT NULL,
    removed_at DATETIME(3),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_favorite_pair (customer_account_id, institution_id),
    KEY ix_favorite_active (customer_account_id, removed_at, updated_at, id),
    CONSTRAINT fk_favorite_customer FOREIGN KEY (customer_account_id) REFERENCES account (id),
    CONSTRAINT fk_favorite_institution FOREIGN KEY (institution_id) REFERENCES institution (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS complaint (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    opened_by BIGINT NOT NULL,
    category VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    description TEXT NOT NULL,
    status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL DEFAULT 'OPEN',
    closed_by BIGINT,
    closed_at DATETIME(3),
    resolution TEXT,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    KEY ix_complaint_queue (status, created_at, id),
    KEY ix_complaint_order_time (order_id, created_at, id),
    CONSTRAINT fk_complaint_order_customer FOREIGN KEY (order_id, opened_by) REFERENCES foster_order (id, customer_account_id),
    CONSTRAINT fk_complaint_closer FOREIGN KEY (closed_by) REFERENCES account (id),
    CONSTRAINT ck_complaint_resolution CHECK (
        (status IN ('OPEN', 'IN_PROGRESS') AND closed_by IS NULL AND closed_at IS NULL AND resolution IS NULL)
        OR (status IN ('RESOLVED', 'REJECTED') AND closed_by IS NOT NULL
            AND closed_at IS NOT NULL AND closed_at >= created_at AND resolution IS NOT NULL)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS complaint_entry (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    complaint_id BIGINT NOT NULL,
    actor_account_id BIGINT NOT NULL,
    entry_type VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    content TEXT NOT NULL,
    from_status VARCHAR(32) COLLATE utf8mb4_bin,
    to_status VARCHAR(32) COLLATE utf8mb4_bin,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_complaint_entry_time (complaint_id, created_at, id),
    CONSTRAINT fk_complaint_entry_complaint FOREIGN KEY (complaint_id) REFERENCES complaint (id),
    CONSTRAINT fk_complaint_entry_actor FOREIGN KEY (actor_account_id) REFERENCES account (id),
    CONSTRAINT ck_complaint_entry_type CHECK (entry_type IN ('INSTITUTION_RESPONSE', 'ADMIN_NOTE', 'STATUS_CHANGE')),
    CONSTRAINT ck_complaint_entry_status CHECK (
        (entry_type <> 'STATUS_CHANGE' AND from_status IS NULL AND to_status IS NULL)
        OR (entry_type = 'STATUS_CHANGE' AND from_status IS NOT NULL AND to_status IS NOT NULL
            AND from_status <> to_status AND from_status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'REJECTED')
            AND to_status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'REJECTED'))
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- 通知投递任务与收件箱
CREATE TABLE IF NOT EXISTS notification_outbox (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    event_key VARCHAR(128) COLLATE utf8mb4_bin NOT NULL,
    account_id BIGINT NOT NULL,
    category VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    title VARCHAR(160) NOT NULL,
    content TEXT NOT NULL,
    resource_type VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    resource_id BIGINT NOT NULL,
    status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL DEFAULT 'PENDING',
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    delivered_at DATETIME(3),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_outbox_event_recipient (account_id, event_key),
    UNIQUE KEY uk_outbox_id_recipient (id, account_id),
    KEY ix_outbox_poll (status, next_attempt_at, id),
    CONSTRAINT fk_outbox_recipient FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT ck_outbox_attempts CHECK (attempts >= 0),
    CONSTRAINT ck_outbox_delivery CHECK (
        (status = 'PENDING' AND delivered_at IS NULL)
        OR (status = 'DELIVERED' AND delivered_at IS NOT NULL AND delivered_at >= created_at)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS notification (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    account_id BIGINT NOT NULL,
    outbox_id BIGINT NOT NULL,
    category VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    title VARCHAR(160) NOT NULL,
    content TEXT NOT NULL,
    resource_type VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    resource_id BIGINT NOT NULL,
    read_at DATETIME(3),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_notification_outbox (outbox_id),
    KEY ix_notification_inbox (account_id, created_at, id),
    KEY ix_notification_unread (account_id, read_at, created_at, id),
    CONSTRAINT fk_notification_outbox_recipient FOREIGN KEY (outbox_id, account_id) REFERENCES notification_outbox (id, account_id),
    CONSTRAINT ck_notification_read_time CHECK (read_at >= created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- AI 客服知识、产品聊天历史与运行日志
CREATE TABLE IF NOT EXISTS assistant_knowledge (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    category VARCHAR(64) NOT NULL,
    question VARCHAR(255) NOT NULL,
    answer TEXT NOT NULL,
    keywords VARCHAR(512),
    enabled TINYINT NOT NULL DEFAULT 1,
    edited_by BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    KEY ix_knowledge_search (enabled, category, updated_at, id),
    CONSTRAINT fk_knowledge_editor FOREIGN KEY (edited_by) REFERENCES account (id),
    CONSTRAINT ck_knowledge_enabled CHECK (enabled IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS assistant_conversation (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    customer_account_id BIGINT NOT NULL,
    status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL DEFAULT 'ACTIVE',
    last_message_at DATETIME(3),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    KEY ix_conversation_customer_time (customer_account_id, last_message_at, id),
    KEY ix_conversation_status_time (status, last_message_at, id),
    CONSTRAINT fk_conversation_customer FOREIGN KEY (customer_account_id) REFERENCES account (id),
    CONSTRAINT ck_conversation_status CHECK (status IN ('ACTIVE', 'CLOSED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS assistant_run_log (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    request_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    graph_run_id VARCHAR(128) COLLATE utf8mb4_bin,
    intent VARCHAR(64) COLLATE utf8mb4_bin,
    branch VARCHAR(64) COLLATE utf8mb4_bin,
    model_id VARCHAR(128),
    status VARCHAR(32) COLLATE utf8mb4_bin NOT NULL DEFAULT 'RUNNING',
    started_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    finished_at DATETIME(3),
    duration_ms BIGINT,
    failure_category VARCHAR(64) COLLATE utf8mb4_bin,
    error_summary VARCHAR(512),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_assistant_run_request (conversation_id, request_id),
    KEY ix_assistant_run_conversation (conversation_id, started_at, id),
    KEY ix_assistant_run_status (status, started_at, id),
    KEY ix_assistant_run_intent (intent, started_at, id),
    CONSTRAINT fk_assistant_run_conversation FOREIGN KEY (conversation_id) REFERENCES assistant_conversation (id),
    CONSTRAINT ck_assistant_run_result CHECK (
        (status = 'RUNNING' AND finished_at IS NULL AND duration_ms IS NULL)
        OR (status IN ('SUCCESS', 'DEGRADED', 'FAILED') AND finished_at IS NOT NULL
            AND finished_at >= started_at AND duration_ms IS NOT NULL AND duration_ms >= 0)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS assistant_message (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    run_id BIGINT NOT NULL,
    role VARCHAR(32) COLLATE utf8mb4_bin NOT NULL,
    content TEXT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_assistant_message_role (run_id, role),
    CONSTRAINT fk_assistant_message_run FOREIGN KEY (run_id) REFERENCES assistant_run_log (id),
    CONSTRAINT ck_assistant_message_role CHECK (role IN ('USER', 'ASSISTANT'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- 初始参数。重复导入时保留后台已经保存的配置。
-- 退款比例用 0 到 1 的小数存储。模拟充值开关由部署环境控制。
INSERT INTO platform_setting (setting_key, setting_value)
VALUES
    ('ORDER_PAYMENT_TIMEOUT_MINUTES', CAST('30' AS JSON)),
    ('DEMO_TOPUP_MAX_AMOUNT', CAST('1000.00' AS JSON)),
    ('DEFAULT_CANCELLATION_RULE', JSON_OBJECT(
        'version', 1,
        'beforeCheckInRatio', 1.00,
        'afterCheckInRatio', 0.50,
        'roundingMode', 'HALF_UP'
    )),
    ('UPLOAD_LIMITS', JSON_OBJECT(
        'imageMaxBytes', 10485760,
        'videoMaxBytes', 52428800,
        'documentMaxBytes', 10485760,
        'maxFilesPerRecord', 8
    ))
ON DUPLICATE KEY UPDATE setting_key = platform_setting.setting_key;

-- 管理员由部署时的初始化流程写入 account，密码由应用使用 BCrypt 生成哈希。
-- 演示账号、机构与预约日期可在本地环境初始化后按需导入。
