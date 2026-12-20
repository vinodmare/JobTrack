CREATE TABLE interview_preparations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    application_id BIGINT NOT NULL,
    resume_id BIGINT NOT NULL,
    content_hash CHAR(64) NOT NULL,
    prompt_version VARCHAR(80) NOT NULL,
    model VARCHAR(120) NOT NULL,
    input_tokens INT NOT NULL DEFAULT 0,
    output_tokens INT NOT NULL DEFAULT 0,
    response_json JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_interview_prep_content UNIQUE (user_id, application_id, resume_id, content_hash),
    CONSTRAINT uq_interview_prep_id_user UNIQUE (id, user_id),
    CONSTRAINT fk_interview_prep_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_interview_prep_application_user FOREIGN KEY (application_id, user_id)
        REFERENCES job_applications(id, user_id) ON DELETE CASCADE,
    CONSTRAINT fk_interview_prep_resume_user FOREIGN KEY (resume_id, user_id)
        REFERENCES resumes(id, user_id) ON DELETE CASCADE,
    INDEX idx_interview_preparations_owner (user_id, application_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE mock_interview_sessions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    preparation_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    started_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6) NULL,
    total_score INT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_mock_session_id_user UNIQUE (id, user_id),
    CONSTRAINT fk_mock_session_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_mock_session_preparation_user FOREIGN KEY (preparation_id, user_id)
        REFERENCES interview_preparations(id, user_id) ON DELETE CASCADE,
    CONSTRAINT ck_mock_session_status CHECK (status IN ('OPEN', 'COMPLETED')),
    CONSTRAINT ck_mock_session_score CHECK (total_score IS NULL OR total_score BETWEEN 0 AND 100),
    INDEX idx_mock_sessions_owner (user_id, started_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE mock_interview_answers (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    session_id BIGINT NOT NULL,
    question_index INT NOT NULL,
    answer_hash CHAR(64) NOT NULL,
    answer_text VARCHAR(4000) NOT NULL,
    score INT NOT NULL,
    feedback_json JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_mock_answer_session_question UNIQUE (session_id, question_index),
    CONSTRAINT fk_mock_answer_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_mock_answer_session_user FOREIGN KEY (session_id, user_id)
        REFERENCES mock_interview_sessions(id, user_id) ON DELETE CASCADE,
    CONSTRAINT ck_mock_answer_index CHECK (question_index >= 0),
    CONSTRAINT ck_mock_answer_score CHECK (score BETWEEN 0 AND 100),
    INDEX idx_mock_answers_owner_session (user_id, session_id, question_index)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
