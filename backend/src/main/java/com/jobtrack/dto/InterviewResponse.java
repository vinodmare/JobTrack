package com.jobtrack.dto;

import com.jobtrack.entity.Interview;
import com.jobtrack.entity.InterviewType;
import java.time.Instant;

public record InterviewResponse(Long id, Long applicationId, InterviewType type, Instant scheduledAt,
                                String notes, String outcome) {
    public static InterviewResponse from(Interview i) {
        return new InterviewResponse(i.getId(), i.getApplicationId(), i.getType(), i.getScheduledAt(),
                i.getNotes(), i.getOutcome());
    }
}
