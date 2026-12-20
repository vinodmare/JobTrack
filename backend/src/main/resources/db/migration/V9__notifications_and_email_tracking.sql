CREATE TABLE notification_preferences (
    user_id BIGINT NOT NULL,
    digest_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    follow_up_reminders BOOLEAN NOT NULL DEFAULT TRUE,
    interview_reminders BOOLEAN NOT NULL DEFAULT TRUE,
    weekly_summary BOOLEAN NOT NULL DEFAULT FALSE,
    strong_matches BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (user_id),
    CONSTRAINT fk_notification_preferences_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE notification_deliveries (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    delivery_key VARCHAR(120) NOT NULL,
    category VARCHAR(30) NOT NULL,
    reserved_at DATETIME(6) NOT NULL,
    sent_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_notification_delivery_user_key UNIQUE (user_id, delivery_key),
    CONSTRAINT fk_notification_delivery_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_notification_delivery_owner_time (user_id, reserved_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE gmail_connections (
    user_id BIGINT NOT NULL,
    access_token_ciphertext TEXT NULL,
    refresh_token_ciphertext TEXT NULL,
    access_expires_at DATETIME(6) NULL,
    state_hash VARCHAR(64) NULL,
    state_expires_at DATETIME(6) NULL,
    last_sync_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (user_id),
    CONSTRAINT fk_gmail_connections_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_gmail_connection_state (state_hash, state_expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE email_status_suggestions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    application_id BIGINT NOT NULL,
    source_message_hash CHAR(64) NOT NULL,
    company VARCHAR(150) NOT NULL,
    suggested_status VARCHAR(20) NOT NULL,
    rule_reason VARCHAR(160) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    resolved_at DATETIME(6) NULL,
    accepted BOOLEAN NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_email_suggestion_message UNIQUE (user_id, source_message_hash),
    CONSTRAINT fk_email_suggestion_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_email_suggestion_application FOREIGN KEY (application_id, user_id)
        REFERENCES job_applications(id, user_id) ON DELETE CASCADE,
    CONSTRAINT ck_email_suggestion_status CHECK (suggested_status IN ('SCREENING', 'INTERVIEW', 'OFFER', 'REJECTED')),
    INDEX idx_email_suggestions_pending (user_id, resolved_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

