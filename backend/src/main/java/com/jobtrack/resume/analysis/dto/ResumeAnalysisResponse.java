package com.jobtrack.resume.analysis.dto;

import java.time.Instant;
import java.util.List;

public record ResumeAnalysisResponse(
        long id,
        long resumeId,
        int overallScore,
        int atsScore,
        String summary,
        List<String> skillsDetected,
        Integer experienceYears,
        ResumeAnalysisReport.SectionFeedback sectionFeedback,
        List<String> improvementSuggestions,
        ResumeAnalysisReport.JobMatch jobMatch,
        ResumeAnalysisReport.SubScores subScores,
        List<String> strengths,
        List<String> weaknesses,
        List<ResumeAnalysisReport.Suggestion> suggestions,
        List<String> missingKeywords,
        String targetRole,
        String promptVersion,
        String model,
        int inputTokens,
        int outputTokens,
        long latencyMs,
        boolean cached,
        Instant createdAt) { }
