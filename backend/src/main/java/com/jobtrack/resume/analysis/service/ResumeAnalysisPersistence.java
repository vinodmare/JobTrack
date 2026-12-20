package com.jobtrack.resume.analysis.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtrack.ai.AnalysisCache;
import com.jobtrack.resume.analysis.dto.ResumeAnalysisReport;
import com.jobtrack.resume.analysis.entity.ResumeAnalysis;
import com.jobtrack.resume.analysis.repository.ResumeAnalysisRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Keeps database transactions short and outside the provider network call. */
@Service
public class ResumeAnalysisPersistence {
    private final ResumeAnalysisRepository analyses;
    private final ObjectMapper mapper;

    public ResumeAnalysisPersistence(ResumeAnalysisRepository analyses, ObjectMapper mapper) {
        this.analyses = analyses;
        this.mapper = mapper;
    }

    @Transactional
    public ResumeAnalysis save(long userId, long resumeId, AnalysisCache.CachedAnalysis result,
                              String promptVersion, boolean cached) {
        ResumeAnalysisReport report = result.report();
        return analyses.save(new ResumeAnalysis(userId, resumeId, report,
                write(report.strengths()), write(report.weaknesses()), write(report.suggestions()),
                write(report.missingKeywords()), write(report), promptVersion, result.model(), cached ? 0 : result.inputTokens(),
                cached ? 0 : result.outputTokens(), cached ? 0 : result.providerLatencyMs(), cached));
    }

    @Transactional(readOnly = true)
    public List<ResumeAnalysis> history(long userId, long resumeId) {
        return analyses.findAllByResumeIdAndUserIdOrderByCreatedAtDesc(resumeId, userId);
    }

    private String write(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Analysis could not be saved", ex); }
    }
}
