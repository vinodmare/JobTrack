ALTER TABLE discovered_jobs
    ADD COLUMN work_arrangement VARCHAR(12) NOT NULL DEFAULT 'ONSITE' AFTER remote;

UPDATE discovered_jobs
SET work_arrangement = CASE WHEN remote = TRUE THEN 'REMOTE' ELSE 'ONSITE' END;

ALTER TABLE discovered_jobs
    ADD CONSTRAINT chk_discovered_jobs_work_arrangement
        CHECK (work_arrangement IN ('REMOTE', 'ONSITE', 'HYBRID'));
