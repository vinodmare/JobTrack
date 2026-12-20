package com.jobtrack.interview.dto;

import java.time.Instant;

public record InterviewPreparationResponse(long id, long applicationId, long resumeId, String promptVersion,
                                           String model, int inputTokens, int outputTokens, boolean cached,
                                           InterviewPreparationReport report, Instant createdAt) { }
