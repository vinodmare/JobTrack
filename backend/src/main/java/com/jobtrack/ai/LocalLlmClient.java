package com.jobtrack.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtrack.resume.analysis.dto.ResumeAnalysisReport;

/** Runs resume analysis locally and keeps other AI features in clearly labeled demo mode. */
public class LocalLlmClient extends FakeLlmClient {
    private final LocalResumeAnalyzer analyzer;

    public LocalLlmClient(ObjectMapper mapper, LocalResumeAnalyzer analyzer) {
        super(mapper);
        this.analyzer = analyzer;
    }

    @Override public String modelName() { return "jobtrack-local-v1"; }
    @Override public boolean usesLocalResumeAnalysis() { return true; }

    @Override
    public LlmResult<ResumeAnalysisReport> analyzeResume(LlmRequest request, String resume,
                                                          String targetRole, String jobDescription) {
        return new LlmResult<>(analyzer.analyze(resume, targetRole, jobDescription), 0, 0, modelName());
    }
}
