ALTER TABLE account
    ADD COLUMN staff_institution_id BIGINT NULL,
    ADD COLUMN staff_disabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN staff_temp_password_expires_at DATETIME(3) NULL,
    ADD KEY ix_account_staff (staff_institution_id, id),
    ADD CONSTRAINT fk_account_staff_institution FOREIGN KEY (staff_institution_id) REFERENCES institution (id),
    ADD CONSTRAINT ck_account_staff CHECK (
        (staff_institution_id IS NOT NULL AND role = 'INSTITUTION')
        OR (staff_institution_id IS NULL AND NOT staff_disabled AND staff_temp_password_expires_at IS NULL)
    );

CREATE TABLE institution_staff_audit (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    institution_id BIGINT NOT NULL,
    actor_account_id BIGINT NOT NULL,
    staff_account_id BIGINT NOT NULL,
    action VARCHAR(32) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    KEY ix_staff_audit_institution (institution_id, created_at, id),
    CONSTRAINT fk_staff_audit_institution FOREIGN KEY (institution_id) REFERENCES institution (id),
    CONSTRAINT fk_staff_audit_actor FOREIGN KEY (actor_account_id) REFERENCES account (id),
    CONSTRAINT fk_staff_audit_staff FOREIGN KEY (staff_account_id) REFERENCES account (id)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
