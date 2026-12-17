ALTER TABLE media_file DROP CHECK ck_media_purpose,
    ADD CONSTRAINT ck_media_purpose CHECK (
        purpose IN ('AVATAR', 'PET_PHOTO', 'INSTITUTION_ENVIRONMENT', 'INSTITUTION_DOCUMENT',
                    'HEALTH_RECORD', 'CHAT_IMAGE', 'SERVICE_PACKAGE_IMAGE')
    );

CREATE TABLE service_package_media (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    service_id BIGINT NOT NULL,
    file_id BIGINT NOT NULL,
    category VARCHAR(16) COLLATE utf8mb4_bin NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_service_media_file (file_id),
    KEY ix_service_media_display (service_id, category, sort_order, id),
    CONSTRAINT fk_service_media_service FOREIGN KEY (service_id) REFERENCES service_package (id),
    CONSTRAINT fk_service_media_file FOREIGN KEY (file_id) REFERENCES media_file (id),
    CONSTRAINT ck_service_media_category CHECK (category IN ('ENVIRONMENT', 'FOOD')),
    CONSTRAINT ck_service_media_sort CHECK (sort_order >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
