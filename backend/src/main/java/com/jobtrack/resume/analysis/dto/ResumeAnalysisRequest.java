package com.jobtrack.resume.analysis.dto;

import jakarta.validation.constraints.Size;

public record ResumeAnalysisRequest(
        @Size(max = 160) String targetRole,
        @Size(max = 8000) String jobDescription,
        @Size(max = 150) String company,
        @Size(max = 2048) String applyUrl) {
    public ResumeAnalysisRequest(String targetRole, String jobDescription) { this(targetRole, jobDescription, null, null); }
}
