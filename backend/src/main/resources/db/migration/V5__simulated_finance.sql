ALTER TABLE wallet_ledger ADD COLUMN topup_method VARCHAR(24) COLLATE utf8mb4_bin,
    ADD CONSTRAINT ck_ledger_topup_method CHECK (topup_method IS NULL OR
        (business_type = 'DEMO_TOPUP' AND topup_method IN ('WECHAT', 'ALIPAY', 'BANK_CARD')));

CREATE TABLE site_owner (
    id TINYINT NOT NULL PRIMARY KEY,
    account_id BIGINT NOT NULL UNIQUE,
    CONSTRAINT ck_site_owner_singleton CHECK (id = 1),
    CONSTRAINT fk_site_owner_account FOREIGN KEY (account_id) REFERENCES account(id)
) ENGINE=InnoDB;

CREATE TABLE commission_rule (
    version INT NOT NULL PRIMARY KEY,
    first_rate DECIMAL(5,4) NOT NULL,
    second_rate DECIMAL(5,4) NOT NULL,
    third_rate DECIMAL(5,4) NOT NULL,
    created_by BIGINT,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT fk_commission_editor FOREIGN KEY (created_by) REFERENCES account(id),
    CONSTRAINT ck_commission_rates CHECK (first_rate BETWEEN 0 AND 1 AND second_rate BETWEEN 0 AND first_rate
        AND third_rate BETWEEN 0 AND second_rate)
) ENGINE=InnoDB;

INSERT INTO commission_rule(version, first_rate, second_rate, third_rate) VALUES (1, 0.08, 0.06, 0.04);

ALTER TABLE foster_order ADD COLUMN commission_rule_version INT,
    ADD CONSTRAINT fk_order_commission_rule FOREIGN KEY (commission_rule_version) REFERENCES commission_rule(version);

CREATE TABLE institution_wallet (
    institution_id BIGINT NOT NULL PRIMARY KEY,
    available_balance DECIMAL(16,2) NOT NULL DEFAULT 0,
    frozen_balance DECIMAL(16,2) NOT NULL DEFAULT 0,
    CONSTRAINT fk_institution_wallet_owner FOREIGN KEY (institution_id) REFERENCES institution(id),
    CONSTRAINT ck_institution_wallet_balances CHECK (available_balance >= 0 AND frozen_balance >= 0)
) ENGINE=InnoDB;

INSERT INTO institution_wallet(institution_id) SELECT id FROM institution;

CREATE TABLE order_settlement (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL UNIQUE,
    institution_id BIGINT NOT NULL,
    rule_version INT NOT NULL,
    paid_amount DECIMAL(10,2) NOT NULL,
    refunded_amount DECIMAL(10,2) NOT NULL,
    commission_amount DECIMAL(10,2) NOT NULL,
    institution_amount DECIMAL(10,2) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_settlement_time (created_at, id),
    KEY ix_settlement_institution_time (institution_id, created_at, id),
    CONSTRAINT fk_settlement_order FOREIGN KEY (order_id) REFERENCES foster_order(id),
    CONSTRAINT fk_settlement_wallet FOREIGN KEY (institution_id) REFERENCES institution_wallet(institution_id),
    CONSTRAINT fk_settlement_rule FOREIGN KEY (rule_version) REFERENCES commission_rule(version),
    CONSTRAINT ck_settlement_amounts CHECK (paid_amount > 0 AND refunded_amount >= 0 AND commission_amount >= 0
        AND institution_amount >= 0 AND paid_amount = refunded_amount + commission_amount + institution_amount)
) ENGINE=InnoDB;

CREATE TABLE institution_withdrawal (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    institution_id BIGINT NOT NULL,
    request_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    amount DECIMAL(10,2) NOT NULL,
    status VARCHAR(16) COLLATE utf8mb4_bin NOT NULL DEFAULT 'PENDING',
    reviewer_id BIGINT,
    review_note VARCHAR(500),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    reviewed_at DATETIME(3),
    UNIQUE KEY uk_withdrawal_request (institution_id, request_id),
    KEY ix_withdrawal_queue (status, created_at, id),
    KEY ix_withdrawal_institution_time (institution_id, created_at, id),
    CONSTRAINT fk_withdrawal_wallet FOREIGN KEY (institution_id) REFERENCES institution_wallet(institution_id),
    CONSTRAINT fk_withdrawal_reviewer FOREIGN KEY (reviewer_id) REFERENCES account(id),
    CONSTRAINT ck_withdrawal_amount CHECK (amount > 0),
    CONSTRAINT ck_withdrawal_status CHECK (
        (status = 'PENDING' AND reviewer_id IS NULL AND reviewed_at IS NULL AND review_note IS NULL)
        OR (status IN ('APPROVED', 'REJECTED') AND reviewer_id IS NOT NULL AND reviewed_at IS NOT NULL AND review_note IS NOT NULL)
    )
) ENGINE=InnoDB;

CREATE TABLE institution_wallet_ledger (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    institution_id BIGINT NOT NULL,
    event_type VARCHAR(24) COLLATE utf8mb4_bin NOT NULL,
    settlement_id BIGINT,
    withdrawal_id BIGINT,
    amount DECIMAL(10,2) NOT NULL,
    available_after DECIMAL(16,2) NOT NULL,
    frozen_after DECIMAL(16,2) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_institution_ledger_settlement (settlement_id),
    UNIQUE KEY uk_institution_ledger_withdrawal (withdrawal_id, event_type),
    KEY ix_institution_ledger_time (institution_id, created_at, id),
    CONSTRAINT fk_institution_ledger_wallet FOREIGN KEY (institution_id) REFERENCES institution_wallet(institution_id),
    CONSTRAINT fk_institution_ledger_settlement FOREIGN KEY (settlement_id) REFERENCES order_settlement(id),
    CONSTRAINT fk_institution_ledger_withdrawal FOREIGN KEY (withdrawal_id) REFERENCES institution_withdrawal(id),
    CONSTRAINT ck_institution_ledger_amounts CHECK (amount >= 0 AND available_after >= 0 AND frozen_after >= 0),
    CONSTRAINT ck_institution_ledger_event CHECK ((event_type = 'ORDER_SETTLEMENT' AND settlement_id IS NOT NULL AND withdrawal_id IS NULL)
        OR (event_type IN ('WITHDRAWAL_REQUESTED', 'WITHDRAWAL_APPROVED', 'WITHDRAWAL_REJECTED')
            AND withdrawal_id IS NOT NULL AND settlement_id IS NULL AND amount > 0))
) ENGINE=InnoDB;
