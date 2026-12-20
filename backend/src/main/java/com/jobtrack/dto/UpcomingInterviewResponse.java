package com.jobtrack.dto;

import com.jobtrack.entity.InterviewType;
import java.time.Instant;

public record UpcomingInterviewResponse(Long id, Long applicationId, String company, String roleTitle,
                                        InterviewType type, Instant scheduledAt) { }
