package com.jobtrack.matching.dto;

import java.time.Instant;

public record RecommendationHistoryResponse(long id, long jobId, String title, String company,
                                            String location, String url, int matchScore,
                                            String frequency, String deliveryStatus, Instant queuedAt) { }
