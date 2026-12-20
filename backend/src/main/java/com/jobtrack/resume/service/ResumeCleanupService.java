package com.jobtrack.resume.service;

import com.jobtrack.resume.repository.ResumeRepository;
import org.springframework.stereotype.Service;

@Service
public class ResumeCleanupService implements ResumeDataCleanup {

    private final ResumeRepository resumes;
    private final FileStorage storage;

    public ResumeCleanupService(ResumeRepository resumes, FileStorage storage) {
        this.resumes = resumes;
        this.storage = storage;
    }

    @Override
    public void deleteAllForUser(long userId) {
        resumes.findAllByUserIdOrderByCreatedAtDesc(userId).forEach(resume -> storage.delete(resume.getStoredKey()));
        storage.deleteAllForUser(userId);
        resumes.deleteAllByUserId(userId);
    }
}
