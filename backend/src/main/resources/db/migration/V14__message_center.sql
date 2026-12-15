CREATE TABLE chat_conversation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    institution_id BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_chat_pair(customer_id,institution_id),
    FOREIGN KEY (customer_id) REFERENCES account(id),
    FOREIGN KEY (institution_id) REFERENCES institution(id)
) ENGINE=InnoDB;

CREATE TABLE chat_channel (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    order_id BIGINT NULL,
    channel_key BIGINT GENERATED ALWAYS AS (IFNULL(order_id,0)) STORED,
    UNIQUE KEY uk_chat_channel(conversation_id,channel_key),
    UNIQUE KEY uk_chat_booking(order_id),
    FOREIGN KEY (conversation_id) REFERENCES chat_conversation(id),
    FOREIGN KEY (order_id) REFERENCES foster_order(id)
) ENGINE=InnoDB;

CREATE TABLE chat_read_state (
    channel_id BIGINT NOT NULL,
    customer_side BOOLEAN NOT NULL,
    message_id BIGINT NOT NULL,
    reader_id BIGINT NOT NULL,
    read_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY(channel_id,customer_side),
    FOREIGN KEY(channel_id) REFERENCES chat_channel(id),
    FOREIGN KEY(reader_id) REFERENCES account(id)
) ENGINE=InnoDB;

INSERT INTO chat_conversation(customer_id,institution_id)
SELECT DISTINCT customer_account_id,institution_id FROM foster_order;
INSERT INTO chat_channel(conversation_id) SELECT id FROM chat_conversation;
INSERT INTO chat_channel(conversation_id,order_id)
SELECT c.id,o.id FROM foster_order o JOIN chat_conversation c
ON c.customer_id=o.customer_account_id AND c.institution_id=o.institution_id;

ALTER TABLE order_message DROP FOREIGN KEY fk_order_message_order;
ALTER TABLE order_message MODIFY order_id BIGINT NULL,
    ADD COLUMN channel_id BIGINT,
    ADD COLUMN read_at DATETIME(3),
    ADD COLUMN reader_id BIGINT,
    ADD COLUMN recalled_at DATETIME(3),
    ADD COLUMN recalled_by BIGINT,
    ADD COLUMN kind VARCHAR(12) NOT NULL DEFAULT 'TEXT',
    ADD CONSTRAINT fk_order_message_order FOREIGN KEY (order_id) REFERENCES foster_order(id);

-- Individual timestamps preserve holes in the legacy read history and visible-only reads.
UPDATE order_message m JOIN chat_channel ch ON ch.order_id=m.order_id
LEFT JOIN notification_outbox b ON b.event_key=CONCAT('order:message:',m.id) AND b.category='ORDER_MESSAGE'
LEFT JOIN notification n ON n.outbox_id=b.id
SET m.channel_id=ch.id,
    m.read_at=CASE WHEN b.status='PENDING' OR (n.id IS NOT NULL AND n.read_at IS NULL)
                   THEN NULL ELSE COALESCE(n.read_at,m.created_at) END;
ALTER TABLE order_message MODIFY channel_id BIGINT NOT NULL,
    DROP INDEX uk_order_message_request,
    ADD UNIQUE KEY uk_message_request(channel_id,sender_id,client_message_id),
    ADD KEY ix_channel_history(channel_id,id),
    ADD KEY ix_channel_unread(channel_id,read_at,recalled_at,id),
    ADD CONSTRAINT fk_message_channel FOREIGN KEY(channel_id) REFERENCES chat_channel(id),
    ADD CONSTRAINT ck_chat_kind CHECK(kind IN ('TEXT','IMAGE'));

INSERT INTO chat_read_state(channel_id,customer_side,message_id,reader_id,read_at)
SELECT m.channel_id,m.sender_id<>c.customer_id,MAX(m.id),
       MAX(IF(m.sender_id<>c.customer_id,c.customer_id,i.owner_account_id)),MAX(m.read_at)
FROM order_message m JOIN chat_channel h ON h.id=m.channel_id
JOIN chat_conversation c ON c.id=h.conversation_id JOIN institution i ON i.id=c.institution_id
WHERE m.read_at IS NOT NULL GROUP BY m.channel_id,(m.sender_id<>c.customer_id),c.customer_id,i.owner_account_id;

UPDATE notification_outbox SET status='DELIVERED',delivered_at=GREATEST(created_at,CURRENT_TIMESTAMP(3))
WHERE category='ORDER_MESSAGE' AND status='PENDING';
UPDATE notification SET read_at=GREATEST(created_at,CURRENT_TIMESTAMP(3))
WHERE category='ORDER_MESSAGE' AND read_at IS NULL;

ALTER TABLE media_file DROP CHECK ck_media_purpose,
    ADD CONSTRAINT ck_media_purpose CHECK (purpose IN
        ('AVATAR','PET_PHOTO','INSTITUTION_ENVIRONMENT','INSTITUTION_DOCUMENT','HEALTH_RECORD','CHAT_IMAGE'));
CREATE TABLE chat_message_media (
    message_id BIGINT PRIMARY KEY,
    file_id BIGINT NOT NULL UNIQUE,
    FOREIGN KEY(message_id) REFERENCES order_message(id),
    FOREIGN KEY(file_id) REFERENCES media_file(id)
) ENGINE=InnoDB;
