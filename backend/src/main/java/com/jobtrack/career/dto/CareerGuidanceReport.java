package com.jobtrack.career.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CareerGuidanceReport(
        @NotBlank @Size(max = 2000) String careerSummary,
        @NotEmpty @Size(max = 8) List<@Valid NextAction> nextActions,
        @Size(max = 8) List<@Valid SkillRoadmapItem> skillRoadmap,
        @NotEmpty @Size(max = 8) List<@NotBlank @Size(max = 500) String> applicationStrategy,
        @NotEmpty @Size(max = 8) List<@NotBlank @Size(max = 500) String> interviewPlan,
        @Size(max = 8) List<@NotBlank @Size(max = 500) String> questionsToReflectOn) {

    public record NextAction(@NotBlank @Size(max = 120) String title,
                             @NotBlank @Size(max = 600) String action,
                             @NotBlank @Size(max = 500) String reason,
                             @NotBlank @Size(max = 60) String timeframe,
                             @NotBlank @Size(max = 500) String resumeEvidence) { }

    public record SkillRoadmapItem(@NotBlank @Size(max = 100) String skill,
                                   @NotBlank @Size(max = 500) String reason,
                                   @NotBlank @Size(max = 500) String practice) { }
}
