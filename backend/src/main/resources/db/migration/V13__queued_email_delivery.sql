ALTER TABLE notification_preferences
    ADD COLUMN welcome_email BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN application_activity BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN resume_activity BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE mail_queue (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    category VARCHAR(40) NOT NULL,
    recipient_email VARCHAR(320) NOT NULL,
    subject VARCHAR(200) NOT NULL,
    html_body LONGTEXT NOT NULL,
    text_body LONGTEXT NOT NULL,
    dedupe_key VARCHAR(160) NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    sent_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_mail_queue_dedupe UNIQUE (user_id, dedupe_key),
    CONSTRAINT fk_mail_queue_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT ck_mail_queue_status CHECK (status IN ('PENDING','PROCESSING','SENT','FAILED')),
    INDEX idx_mail_queue_dispatch (status, next_attempt_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE mail_logs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    type VARCHAR(40) NOT NULL,
    status VARCHAR(16) NOT NULL,
    timestamp DATETIME(6) NOT NULL,
    error VARCHAR(160) NULL,
    queue_id BIGINT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_mail_logs_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_mail_logs_owner_time (user_id, timestamp)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
