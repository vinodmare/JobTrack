-- Explicit indexes on user_id, status and applied_date as required; (user_id, status) serves the scoped filter query.
CREATE INDEX idx_applications_user_id      ON job_applications (user_id);
CREATE INDEX idx_applications_status       ON job_applications (status);
CREATE INDEX idx_applications_applied_date ON job_applications (applied_date);
CREATE INDEX idx_applications_user_status  ON job_applications (user_id, status);
CREATE INDEX idx_interviews_application_id ON interviews (application_id);
