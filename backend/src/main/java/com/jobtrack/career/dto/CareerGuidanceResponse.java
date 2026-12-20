package com.jobtrack.career.dto;

import java.time.Instant;

public record CareerGuidanceResponse(long id, long resumeId, String targetRole, CareerGuidanceReport report,
                                     String model, int inputTokens, int outputTokens, long latencyMs,
                                     boolean cached, boolean demoMode, Instant createdAt) { }
