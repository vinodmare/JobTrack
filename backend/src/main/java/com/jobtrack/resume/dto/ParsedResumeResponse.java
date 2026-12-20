package com.jobtrack.resume.dto;

import java.util.List;
import java.util.Map;

public record ParsedResumeResponse(
        Map<String, List<String>> sections,
        List<String> skills,
        Integer estimatedYearsExperience,
        List<String> education,
        String contactStrippedPreview) { }
