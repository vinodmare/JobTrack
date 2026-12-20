package com.jobtrack.interview.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record InterviewPreparationReport(
        @NotEmpty @Size(max = 18) List<@Valid Question> questions,
        @NotEmpty @Size(max = 8) List<@NotBlank @Size(max = 500) String> companyTalkingPoints,
        @NotEmpty @Size(max = 8) List<@NotBlank @Size(max = 500) String> questionsToAsk) {
    public record Question(@NotBlank @Size(max = 30) String category,
                           @NotBlank @Size(max = 500) String question,
                           @NotBlank @Size(max = 1500) String sampleAnswer,
                           @NotBlank @Size(max = 500) String resumeEvidence,
                           @NotEmpty @Size(max = 6) List<@NotBlank @Size(max = 240) String> rubric) { }
}
