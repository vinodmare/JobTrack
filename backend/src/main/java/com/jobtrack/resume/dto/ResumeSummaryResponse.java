package com.jobtrack.resume.dto;

import com.jobtrack.resume.entity.Resume;
import com.jobtrack.resume.service.ParsedResume;
import java.time.Instant;
import java.util.List;

public record ResumeSummaryResponse(
        Long id,
        String originalFilename,
        long sizeBytes,
        String sha256,
        Instant parsedAt,
        boolean primary,
        Instant createdAt,
        List<String> skills,
        Integer estimatedYearsExperience,
        List<String> education) {

    public static ResumeSummaryResponse from(Resume resume, ParsedResume parsed) {
        return new ResumeSummaryResponse(resume.getId(), resume.getOriginalFilename(), resume.getSizeBytes(),
                resume.getSha256(), resume.getParsedAt(), resume.isPrimary(), resume.getCreatedAt(),
                parsed.skills(), parsed.estimatedYearsExperience(), parsed.education());
    }
}
