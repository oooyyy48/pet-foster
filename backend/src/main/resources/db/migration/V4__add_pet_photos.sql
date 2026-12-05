ALTER TABLE media_file DROP CHECK ck_media_purpose,
    ADD CONSTRAINT ck_media_purpose CHECK (
        purpose IN ('AVATAR', 'PET_PHOTO', 'INSTITUTION_ENVIRONMENT', 'INSTITUTION_DOCUMENT', 'HEALTH_RECORD')
    );

ALTER TABLE pet ADD COLUMN photo_file_id BIGINT,
    ADD CONSTRAINT fk_pet_photo FOREIGN KEY (photo_file_id) REFERENCES media_file (id);
