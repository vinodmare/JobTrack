package com.jobtrack.resume.dto;

import com.jobtrack.resume.entity.Resume;
import com.jobtrack.resume.service.ParsedResume;
import java.time.Instant;
import java.util.List;

public record ResumeResponse(
        Long id,
        String originalFilename,
        long sizeBytes,
        String sha256,
        Instant parsedAt,
        boolean primary,
        Instant createdAt,
        ParsedResumeResponse parsed) {

    public static ResumeResponse from(Resume resume, ParsedResume parsed) {
        String preview = parsed.contactStrippedText().length() <= 12_000
                ? parsed.contactStrippedText() : parsed.contactStrippedText().substring(0, 12_000);
        ParsedResumeResponse parsedResponse = new ParsedResumeResponse(
                parsed.sections(), List.copyOf(parsed.skills()), parsed.estimatedYearsExperience(),
                parsed.education(), preview);
        return new ResumeResponse(resume.getId(), resume.getOriginalFilename(), resume.getSizeBytes(),
                resume.getSha256(), resume.getParsedAt(), resume.isPrimary(), resume.getCreatedAt(), parsedResponse);
    }
}
