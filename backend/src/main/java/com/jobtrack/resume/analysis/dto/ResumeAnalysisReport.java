package com.jobtrack.resume.analysis.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Validated model output. Keep this schema small and stable for prompt versioning. */
public record ResumeAnalysisReport(
        @Min(0) @Max(100) int overallScore,
        @Min(0) @Max(100) int atsScore,
        @NotBlank @Size(max = 1200) String summary,
        @NotNull @Size(max = 40) List<@NotBlank @Size(max = 80) String> skillsDetected,
        @Min(0) @Max(60) Integer experienceYears,
        @NotNull @Valid SectionFeedback sectionFeedback,
        @NotNull @Size(max = 12) List<@NotBlank @Size(max = 500) String> improvementSuggestions,
        @Valid JobMatch jobMatch,
        @NotNull @Valid SubScores subScores,
        @NotNull @Size(min = 1, max = 8) List<@NotBlank @Size(max = 400) String> strengths,
        @NotNull @Size(min = 1, max = 8) List<@NotBlank @Size(max = 400) String> weaknesses,
        @NotNull @Size(max = 8) List<@Valid Suggestion> suggestions,
        @NotNull @Size(max = 20) List<@NotBlank @Size(max = 100) String> missingKeywords,
        @Size(max = 160) String targetRole) {

    public record SectionFeedback(@NotBlank @Size(max = 400) String summary,
                                  @NotBlank @Size(max = 400) String experience,
                                  @NotBlank @Size(max = 400) String education,
                                  @NotBlank @Size(max = 400) String skills,
                                  @NotBlank @Size(max = 400) String projects) { }

    public record JobMatch(@Min(0) @Max(100) int score,
                           @NotNull @Size(max = 40) List<@NotBlank @Size(max = 80) String> matchedSkills,
                           @NotNull @Size(max = 40) List<@NotBlank @Size(max = 80) String> missingSkills,
                           @NotBlank @Size(max = 120) String verdict) { }

    public record SubScores(
            @Min(0) @Max(100) int impact,
            @Min(0) @Max(100) int clarity,
            @Min(0) @Max(100) int keywords,
            @Min(0) @Max(100) int formattingAts,
            @Min(0) @Max(100) int structure) { }

    public record Suggestion(
            @NotBlank @Size(max = 600) String originalBullet,
            @NotBlank @Size(max = 700) String rewrittenBullet,
            @NotBlank @Size(max = 400) String reason) { }
}
