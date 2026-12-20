package com.jobtrack.ai;

import com.jobtrack.resume.analysis.dto.ResumeAnalysisReport;

/** Provider boundary. Implementations return a validated Java value, never raw provider text. */
public interface LlmClient {
    <T> T generateJson(LlmRequest request, Class<T> schema);

    default <T> LlmResult<T> generateJsonWithUsage(LlmRequest request, Class<T> schema) {
        return new LlmResult<>(generateJson(request, schema), 0, 0, request.model());
    }

    default String modelName() { return "unknown"; }

    default boolean usesLocalResumeAnalysis() { return false; }

    default LlmResult<ResumeAnalysisReport> analyzeResume(LlmRequest request, String resume,
                                                          String targetRole, String jobDescription) {
        return generateJsonWithUsage(request, ResumeAnalysisReport.class);
    }
}
