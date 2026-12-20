ALTER TABLE resumes
    ADD CONSTRAINT uq_resumes_id_user UNIQUE (id, user_id);

CREATE TABLE match_preferences (
    user_id            BIGINT       NOT NULL,
    preferred_location VARCHAR(150) NULL,
    remote_preference  VARCHAR(20)  NOT NULL DEFAULT 'ANY',
    min_salary         INT          NULL,
    updated_at         DATETIME(6)  NOT NULL,
    PRIMARY KEY (user_id),
    CONSTRAINT fk_match_preferences_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT ck_match_preferences_remote CHECK (remote_preference IN ('ANY', 'REMOTE_ONLY', 'ONSITE_ONLY')),
    CONSTRAINT ck_match_preferences_salary CHECK (min_salary IS NULL OR min_salary >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE job_matches (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    user_id          BIGINT       NOT NULL,
    resume_id        BIGINT       NOT NULL,
    job_id           BIGINT       NOT NULL,
    score            INT          NOT NULL,
    skill_score      INT          NOT NULL,
    seniority_score  INT          NOT NULL,
    location_score   INT          NOT NULL,
    salary_score     INT          NOT NULL,
    matched_skills   JSON         NOT NULL,
    missing_skills   JSON         NOT NULL,
    breakdown_json   JSON         NOT NULL,
    explanation      VARCHAR(1000) NOT NULL,
    computed_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_job_matches_user_resume_job UNIQUE (user_id, resume_id, job_id),
    CONSTRAINT fk_job_matches_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_job_matches_resume_user FOREIGN KEY (resume_id, user_id)
        REFERENCES resumes(id, user_id) ON DELETE CASCADE,
    CONSTRAINT fk_job_matches_job FOREIGN KEY (job_id) REFERENCES discovered_jobs(id) ON DELETE CASCADE,
    CONSTRAINT ck_job_matches_scores CHECK (
        score BETWEEN 0 AND 100 AND skill_score BETWEEN 0 AND 100
        AND seniority_score BETWEEN 0 AND 100 AND location_score BETWEEN 0 AND 100
        AND salary_score BETWEEN 0 AND 100
    ),
    INDEX idx_job_matches_owner_rank (user_id, score, computed_at),
    INDEX idx_job_matches_resume (user_id, resume_id, computed_at),
    INDEX idx_job_matches_job (job_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
