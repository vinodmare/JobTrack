package com.jobtrack.matching.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import java.util.List;

public record MatchPreferencesRequest(
        @Size(max = 150) String preferredLocation,
        @NotNull RemotePreference remotePreference,
        @PositiveOrZero Integer minSalary,
        @Size(max = 20) List<@NotBlank @Size(max = 100) String> preferredRoles,
        @Size(max = 30) List<@NotBlank @Size(max = 100) String> preferredSkills,
        ExperienceLevelPreference experienceLevel,
        @Min(0) @Max(100) Integer minimumMatchScore,
        RecommendationFrequency recommendationFrequency) {
    public MatchPreferencesRequest(String preferredLocation, RemotePreference remotePreference, Integer minSalary) {
        this(preferredLocation, remotePreference, minSalary, null, null, null, null, null);
    }
}
