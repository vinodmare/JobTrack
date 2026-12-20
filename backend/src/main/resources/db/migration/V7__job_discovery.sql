CREATE TABLE discovered_jobs (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    source        VARCHAR(20)   NOT NULL,
    external_id   VARCHAR(255)  NOT NULL,
    dedupe_hash   CHAR(64)      CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    title         VARCHAR(150)  NOT NULL,
    company       VARCHAR(150)  NOT NULL,
    location      VARCHAR(150)  NULL,
    remote        BOOLEAN       NOT NULL DEFAULT FALSE,
    salary_min    INT           NULL,
    salary_max    INT           NULL,
    description   MEDIUMTEXT    NOT NULL,
    url           VARCHAR(1000) NOT NULL,
    posted_at     DATETIME(6)   NULL,
    fetched_at    DATETIME(6)   NOT NULL,
    active        BOOLEAN       NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    CONSTRAINT uq_discovered_jobs_source_external UNIQUE (source, external_id),
    CONSTRAINT uq_discovered_jobs_dedupe UNIQUE (dedupe_hash),
    CONSTRAINT ck_discovered_jobs_source CHECK (source IN ('ARBEITNOW', 'ADZUNA')),
    CONSTRAINT ck_discovered_jobs_salary CHECK (salary_min IS NULL OR salary_max IS NULL OR salary_min <= salary_max),
    INDEX idx_discovered_jobs_active_posted (active, posted_at, id),
    INDEX idx_discovered_jobs_location_remote (active, location, remote)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE saved_searches (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    keywords    VARCHAR(200) NULL,
    location    VARCHAR(150) NULL,
    remote      BOOLEAN      NULL,
    min_salary  INT          NULL,
    frequency   VARCHAR(20)  NOT NULL DEFAULT 'NEVER',
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_saved_searches_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT ck_saved_searches_min_salary CHECK (min_salary IS NULL OR min_salary >= 0),
    CONSTRAINT ck_saved_searches_frequency CHECK (frequency IN ('NEVER', 'DAILY', 'WEEKLY')),
    INDEX idx_saved_searches_user_updated (user_id, updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE dismissed_jobs (
    user_id BIGINT NOT NULL,
    job_id  BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (user_id, job_id),
    CONSTRAINT fk_dismissed_jobs_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_dismissed_jobs_job FOREIGN KEY (job_id) REFERENCES discovered_jobs(id) ON DELETE CASCADE,
    INDEX idx_dismissed_jobs_job (job_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tracked_discovered_jobs (
    user_id       BIGINT NOT NULL,
    job_id        BIGINT NOT NULL,
    application_id BIGINT NOT NULL,
    created_at    DATETIME(6) NOT NULL,
    PRIMARY KEY (user_id, job_id),
    CONSTRAINT uq_tracked_discovered_application UNIQUE (application_id),
    CONSTRAINT fk_tracked_jobs_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_tracked_jobs_job FOREIGN KEY (job_id) REFERENCES discovered_jobs(id) ON DELETE CASCADE,
    CONSTRAINT fk_tracked_jobs_application_user FOREIGN KEY (application_id, user_id)
        REFERENCES job_applications(id, user_id) ON DELETE CASCADE,
    INDEX idx_tracked_discovered_job (job_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE job_source_locks (
    source_key VARCHAR(40) NOT NULL,
    lease_until DATETIME(6) NOT NULL,
    last_success_at DATETIME(6) NULL,
    PRIMARY KEY (source_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
