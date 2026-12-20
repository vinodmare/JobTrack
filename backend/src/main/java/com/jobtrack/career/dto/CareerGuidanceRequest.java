package com.jobtrack.career.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CareerGuidanceRequest(@NotNull Long resumeId,
                                    @NotBlank @Size(min = 2, max = 160) String targetRole,
                                    @Size(max = 8000) String jobDescription) { }
