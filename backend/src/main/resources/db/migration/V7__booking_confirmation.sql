ALTER TABLE foster_order
    ADD COLUMN confirmation_deadline_at DATETIME(3),
    ADD KEY ix_order_confirmation_due (status, confirmation_deadline_at, id),
    ADD KEY ix_order_pet_stay (pet_id, status, check_in_date, check_out_date);

-- Give existing pending bookings a two-hour transition window.
UPDATE foster_order
SET confirmation_deadline_at = UTC_TIMESTAMP(3) + INTERVAL 2 HOUR,
    updated_at = updated_at
WHERE status = 'PENDING_CONFIRMATION';
