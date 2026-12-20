package com.jobtrack.application.dto;

import com.jobtrack.application.entity.ApplicationStatus;
import jakarta.validation.constraints.NotNull;

public record StatusUpdateRequest(@NotNull ApplicationStatus status) { }
