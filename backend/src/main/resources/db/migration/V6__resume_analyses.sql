CREATE TABLE resume_analyses (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    user_id             BIGINT       NOT NULL,
    resume_id           BIGINT       NOT NULL,
    overall_score       INT          NOT NULL,
    impact_score        INT          NOT NULL,
    clarity_score       INT          NOT NULL,
    keywords_score      INT          NOT NULL,
    formatting_ats_score INT         NOT NULL,
    structure_score     INT          NOT NULL,
    strengths_json      LONGTEXT     NOT NULL,
    weaknesses_json     LONGTEXT     NOT NULL,
    suggestions_json    LONGTEXT     NOT NULL,
    missing_keywords_json LONGTEXT   NOT NULL,
    target_role         VARCHAR(255) NULL,
    prompt_version      VARCHAR(32)  NOT NULL,
    model               VARCHAR(255) NOT NULL,
    input_tokens        INT          NOT NULL DEFAULT 0,
    output_tokens       INT          NOT NULL DEFAULT 0,
    latency_ms          BIGINT       NOT NULL DEFAULT 0,
    cached              BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at          DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_resume_analyses_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_resume_analyses_resume FOREIGN KEY (resume_id) REFERENCES resumes (id) ON DELETE CASCADE,
    CONSTRAINT ck_resume_analyses_scores CHECK (
        overall_score BETWEEN 0 AND 100 AND impact_score BETWEEN 0 AND 100
        AND clarity_score BETWEEN 0 AND 100 AND keywords_score BETWEEN 0 AND 100
        AND formatting_ats_score BETWEEN 0 AND 100 AND structure_score BETWEEN 0 AND 100
    ),
    CONSTRAINT ck_resume_analyses_tokens CHECK (input_tokens >= 0 AND output_tokens >= 0 AND latency_ms >= 0),
    INDEX idx_resume_analyses_owner_history (user_id, resume_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
