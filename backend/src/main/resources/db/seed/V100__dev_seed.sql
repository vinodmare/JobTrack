-- DEV ONLY demo data. Loaded only with the "dev" profile. Login: demo@jobtrack.dev / Password123!
INSERT INTO users (id, name, email, password_hash, created_at)
VALUES (1, 'Demo User', 'demo@jobtrack.dev', '$2b$10$TQXvSIdXerR.9AsKappWYOieTSKVW6gTulNkrMH83GLedryAIwGrO', NOW(6));

INSERT INTO job_applications
  (id, user_id, company, role_title, status, job_url, location, salary_min, salary_max, applied_date, next_follow_up_date, notes, created_at, updated_at)
VALUES
  (1, 1, 'Acme Corp',   'Backend Engineer',        'INTERVIEW', 'https://example.com/jobs/acme-backend', 'Remote',        90000, 120000, CURDATE() - INTERVAL 14 DAY, CURDATE() + INTERVAL 2 DAY,  'Referred by a former colleague.', NOW(6), NOW(6)),
  (2, 1, 'Globex',      'Full-Stack Developer',    'APPLIED',   'https://example.com/jobs/globex-fs',    'Berlin',        80000, 100000, CURDATE() - INTERVAL 5 DAY,  CURDATE() + INTERVAL 5 DAY,  NULL, NOW(6), NOW(6)),
  (3, 1, 'Initech',     'Java Developer',          'WISHLIST',  NULL,                                    'Bengaluru',     NULL,  NULL,   NULL,                        NULL,                        'Watch for an opening.', NOW(6), NOW(6)),
  (4, 1, 'Umbrella Ltd','Platform Engineer',       'REJECTED',  'https://example.com/jobs/umbrella',     'London',        95000, 115000, CURDATE() - INTERVAL 30 DAY, NULL,                        'Rejected after the technical round.', NOW(6), NOW(6)),
  (5, 1, 'Hooli',       'Senior Software Engineer','OFFER',     'https://example.com/jobs/hooli',        'San Francisco', 140000,170000, CURDATE() - INTERVAL 40 DAY, CURDATE() + INTERVAL 1 DAY,  'Offer expires end of week.', NOW(6), NOW(6));

INSERT INTO interviews (application_id, type, scheduled_at, notes, outcome) VALUES
  (1, 'PHONE',     NOW(6) - INTERVAL 7 DAY, 'Intro call with the recruiter.', 'Passed'),
  (1, 'TECHNICAL', NOW(6) + INTERVAL 3 DAY, 'System design + live coding.',    NULL),
  (5, 'ONSITE',    NOW(6) - INTERVAL 10 DAY,'Full loop, 5 interviews.',       'Offer extended');
