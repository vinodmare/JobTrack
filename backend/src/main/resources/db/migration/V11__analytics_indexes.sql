CREATE INDEX idx_applications_user_source_created
    ON job_applications (user_id, archived_at, source, created_at);
CREATE INDEX idx_matches_owner_score_time
    ON job_matches (user_id, computed_at, score);
CREATE INDEX idx_interviews_scheduled
    ON interviews (scheduled_at, application_id);
