package com.jobtrack.matching.dto;

import java.time.Instant;
import java.util.List;

public record MatchPreferencesResponse(String preferredLocation, RemotePreference remotePreference,
                                       Integer minSalary, List<String> preferredRoles,
                                       List<String> preferredSkills, ExperienceLevelPreference experienceLevel,
                                       Integer minimumMatchScore, RecommendationFrequency recommendationFrequency,
                                       Instant updatedAt) {
    public MatchPreferencesResponse(String preferredLocation, RemotePreference remotePreference,
                                    Integer minSalary, Instant updatedAt) {
        this(preferredLocation, remotePreference, minSalary, List.of(), List.of(),
                ExperienceLevelPreference.ANY, 75, RecommendationFrequency.NEVER, updatedAt);
    }
}
