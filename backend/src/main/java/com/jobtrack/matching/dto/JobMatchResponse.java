package com.jobtrack.matching.dto;

import com.jobtrack.jobs.dto.DiscoveredJobResponse;
import java.time.Instant;
import java.util.List;

public record JobMatchResponse(long id, long jobId, int score, MatchBreakdown breakdown,
                               List<String> matchedSkills, List<String> missingSkills,
                               String explanation, DiscoveredJobResponse job, Instant computedAt) { }
