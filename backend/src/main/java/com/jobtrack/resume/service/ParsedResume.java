package com.jobtrack.resume.service;

import java.util.List;
import java.util.Map;

public record ParsedResume(
        String contactStrippedText,
        Map<String, List<String>> sections,
        List<String> skills,
        Integer estimatedYearsExperience,
        List<String> education) { }
