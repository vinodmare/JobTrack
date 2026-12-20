CREATE TABLE job_recommendation_email_history (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    job_id BIGINT NOT NULL,
    mail_queue_id BIGINT NULL,
    match_score TINYINT NOT NULL,
    frequency VARCHAR(12) NOT NULL,
    queued_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_recommendation_history_user_job UNIQUE (user_id, job_id),
    CONSTRAINT fk_recommendation_history_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_recommendation_history_job FOREIGN KEY (job_id) REFERENCES discovered_jobs(id) ON DELETE CASCADE,
    CONSTRAINT fk_recommendation_history_mail FOREIGN KEY (mail_queue_id) REFERENCES mail_queue(id) ON DELETE SET NULL,
    CONSTRAINT ck_recommendation_history_score CHECK (match_score BETWEEN 0 AND 100),
    CONSTRAINT ck_recommendation_history_frequency CHECK (frequency IN ('DAILY', 'WEEKLY')),
    INDEX idx_recommendation_history_owner_time (user_id, queued_at DESC, id DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
