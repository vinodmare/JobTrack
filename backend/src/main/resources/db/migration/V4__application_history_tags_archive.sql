ALTER TABLE job_applications
    ADD COLUMN source VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    ADD COLUMN archived_at DATETIME(6) NULL,
    ADD CONSTRAINT ck_applications_source CHECK (source IN ('MANUAL', 'DISCOVERED', 'EMAIL')),
    ADD CONSTRAINT uq_applications_id_user UNIQUE (id, user_id);

CREATE INDEX idx_applications_user_archived_status
    ON job_applications (user_id, archived_at, status);

CREATE TABLE application_status_history (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    application_id BIGINT       NOT NULL,
    user_id        BIGINT       NOT NULL,
    from_status    VARCHAR(20)  NULL,
    to_status      VARCHAR(20)  NOT NULL,
    changed_at     DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT ck_status_history_from CHECK (from_status IS NULL OR from_status IN
        ('WISHLIST','APPLIED','SCREENING','INTERVIEW','OFFER','REJECTED','WITHDRAWN')),
    CONSTRAINT ck_status_history_to CHECK (to_status IN
        ('WISHLIST','APPLIED','SCREENING','INTERVIEW','OFFER','REJECTED','WITHDRAWN')),
    CONSTRAINT fk_status_history_application_user FOREIGN KEY (application_id, user_id)
        REFERENCES job_applications (id, user_id) ON DELETE CASCADE,
    INDEX idx_status_history_user_app_time (user_id, application_id, changed_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE application_tags (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    application_id BIGINT       NOT NULL,
    user_id        BIGINT       NOT NULL,
    tag            VARCHAR(40)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_application_tag UNIQUE (application_id, tag),
    CONSTRAINT fk_application_tags_application_user FOREIGN KEY (application_id, user_id)
        REFERENCES job_applications (id, user_id) ON DELETE CASCADE,
    INDEX idx_application_tags_user_app (user_id, application_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Earlier status transitions cannot be recovered, so retain one truthful initial snapshot per existing row.
INSERT INTO application_status_history (application_id, user_id, from_status, to_status, changed_at)
SELECT id, user_id, NULL, status, created_at
FROM job_applications;
