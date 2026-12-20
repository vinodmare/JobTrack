package com.jobtrack.interview.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record AnswerSubmissionRequest(@PositiveOrZero int questionIndex,
                                      @NotBlank @Size(max = 4000) String answer) { }
