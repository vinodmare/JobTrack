package com.jobtrack.resume.service;

/** Called by account deletion before the user row and its cascading database data are removed. */
public interface ResumeDataCleanup {
    void deleteAllForUser(long userId);
}
