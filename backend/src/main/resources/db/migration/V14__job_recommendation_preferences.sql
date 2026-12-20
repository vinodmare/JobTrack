ALTER TABLE match_preferences
    ADD COLUMN preferred_roles JSON NULL,
    ADD COLUMN preferred_skills JSON NULL,
    ADD COLUMN experience_level VARCHAR(24) NOT NULL DEFAULT 'ANY',
    ADD COLUMN minimum_match_score TINYINT NOT NULL DEFAULT 75,
    ADD COLUMN recommendation_frequency VARCHAR(12) NOT NULL DEFAULT 'NEVER';

UPDATE match_preferences
SET preferred_roles = JSON_ARRAY(), preferred_skills = JSON_ARRAY()
WHERE preferred_roles IS NULL OR preferred_skills IS NULL;

ALTER TABLE match_preferences
    MODIFY COLUMN preferred_roles JSON NOT NULL,
    MODIFY COLUMN preferred_skills JSON NOT NULL,
    ADD CONSTRAINT ck_match_preferences_experience CHECK (experience_level IN ('ANY','ENTRY_LEVEL','UNDER_3_YEARS','OVER_3_YEARS')),
    ADD CONSTRAINT ck_match_preferences_minimum_match CHECK (minimum_match_score BETWEEN 0 AND 100),
    ADD CONSTRAINT ck_match_preferences_recommendation_frequency CHECK (recommendation_frequency IN ('NEVER','DAILY','WEEKLY'));
