package com.jobtrack.ai;

import com.jobtrack.resume.analysis.dto.ResumeAnalysisReport;
import java.util.Optional;

/** Cache boundary deliberately small so it can be replaced by Redis without changing the service. */
public interface AnalysisCache {
    Optional<CachedAnalysis> get(String key);
    void put(String key, CachedAnalysis value);

    record CachedAnalysis(ResumeAnalysisReport report, int inputTokens, int outputTokens,
                         String model, long providerLatencyMs) { }
}
