package com.jobtrack.jobs.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record JSearchTrackRequest(@NotBlank @Size(max = 255) @Pattern(regexp = "[A-Za-z0-9_-]+") String jobId,
                                  @Pattern(regexp = "(?i)[a-z]{2}") String country) { }
