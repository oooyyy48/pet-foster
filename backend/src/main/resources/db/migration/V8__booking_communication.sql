ALTER TABLE foster_order
    ADD COLUMN previous_order_id BIGINT,
    ADD CONSTRAINT fk_order_renewal_previous FOREIGN KEY (previous_order_id, customer_account_id)
        REFERENCES foster_order (id, customer_account_id);

CREATE TABLE order_message (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    sender_id BIGINT NOT NULL,
    client_message_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    content VARCHAR(1000) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_order_message_request (order_id, sender_id, client_message_id),
    KEY ix_order_message_history (order_id, id),
    CONSTRAINT fk_order_message_order FOREIGN KEY (order_id) REFERENCES foster_order (id),
    CONSTRAINT fk_order_message_sender FOREIGN KEY (sender_id) REFERENCES account (id)
) ENGINE=InnoDB;
