ALTER TABLE institution
    ADD COLUMN coordinate_system VARCHAR(24) NOT NULL DEFAULT 'LEGACY_UNVERIFIED',
    ADD CONSTRAINT chk_institution_coordinate_system
        CHECK (coordinate_system IN ('LEGACY_UNVERIFIED', 'GCJ02')),
    ADD KEY ix_institution_geo (status, coordinate_system, longitude, latitude);

ALTER TABLE institution_review
    ADD COLUMN review_type VARCHAR(24) NOT NULL DEFAULT 'ONBOARDING',
    ADD COLUMN previous_location JSON NULL,
    ADD CONSTRAINT chk_institution_review_type
        CHECK (review_type IN ('ONBOARDING', 'LOCATION_CHANGE'));
