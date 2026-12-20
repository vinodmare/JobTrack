CREATE TABLE users (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    name          VARCHAR(100) NOT NULL,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_users_email UNIQUE (email)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE job_applications (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    user_id             BIGINT        NOT NULL,
    company             VARCHAR(150)  NOT NULL,
    role_title          VARCHAR(150)  NOT NULL,
    status              VARCHAR(20)   NOT NULL,
    job_url             VARCHAR(500)  NULL,
    location            VARCHAR(150)  NULL,
    salary_min          INT           NULL,
    salary_max          INT           NULL,
    applied_date        DATE          NULL,
    next_follow_up_date DATE          NULL,
    notes               VARCHAR(2000) NULL,
    created_at          DATETIME(6)   NOT NULL,
    updated_at          DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_applications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_applications_status CHECK (status IN
        ('WISHLIST','APPLIED','SCREENING','INTERVIEW','OFFER','REJECTED','WITHDRAWN')),
    CONSTRAINT ck_applications_salary CHECK (salary_min IS NULL OR salary_max IS NULL OR salary_min <= salary_max)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE interviews (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    application_id BIGINT        NOT NULL,
    type           VARCHAR(20)   NOT NULL,
    scheduled_at   DATETIME(6)   NOT NULL,
    notes          VARCHAR(2000) NULL,
    outcome        VARCHAR(500)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_interviews_application FOREIGN KEY (application_id) REFERENCES job_applications (id) ON DELETE CASCADE,
    CONSTRAINT ck_interviews_type CHECK (type IN ('PHONE','TECHNICAL','ONSITE','HR'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
