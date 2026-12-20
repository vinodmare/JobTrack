package com.jobtrack.interview.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record InterviewAnswerFeedback(@Min(0) @Max(100) int score,
                                      @NotBlank @Size(max = 1500) String feedback,
                                      @NotEmpty @Size(max = 6) List<@NotBlank @Size(max = 240) String> rubricFeedback) { }
