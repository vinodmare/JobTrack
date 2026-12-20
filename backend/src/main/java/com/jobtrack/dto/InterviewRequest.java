package com.jobtrack.dto;

import com.jobtrack.entity.InterviewType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record InterviewRequest(
        @NotNull InterviewType type,
        @NotNull Instant scheduledAt,
        @Size(max = 2000) String notes,
        @Size(max = 500) String outcome) { }
