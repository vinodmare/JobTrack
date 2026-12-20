ALTER TABLE resume_analyses
    ADD COLUMN report_json LONGTEXT NULL AFTER missing_keywords_json;
