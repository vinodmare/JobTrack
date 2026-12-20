CREATE TABLE resumes (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    user_id           BIGINT       NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    stored_key        VARCHAR(512) NOT NULL,
    size_bytes        BIGINT       NOT NULL,
    sha256            VARCHAR(64) NOT NULL,
    parsed_text       LONGTEXT     NOT NULL,
    parsed_at         DATETIME(6)  NOT NULL,
    is_primary        BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_resumes_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_resumes_size CHECK (size_bytes > 0 AND size_bytes <= 5242880),
    INDEX idx_resumes_user_created (user_id, created_at),
    INDEX idx_resumes_user_primary (user_id, is_primary)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
