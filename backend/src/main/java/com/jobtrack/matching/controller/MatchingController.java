package com.jobtrack.matching.controller;

import com.jobtrack.matching.dto.JobMatchResponse;
import com.jobtrack.matching.dto.MatchPreferencesRequest;
import com.jobtrack.matching.dto.MatchPreferencesResponse;
import com.jobtrack.matching.dto.RecommendationHistoryResponse;
import com.jobtrack.matching.service.MatchingService;
import com.jobtrack.matching.service.JobRecommendationService;
import com.jobtrack.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/matches")
public class MatchingController {
    private final MatchingService matching;
    private final JobRecommendationService recommendations;

    public MatchingController(MatchingService matching, JobRecommendationService recommendations) {
        this.matching = matching;
        this.recommendations = recommendations;
    }

    @Operation(summary = "List jobs ranked for the signed-in user", description = "Scores active listings against the caller's primary resume and private matching preferences. Results are deterministic and sorted by score.")
    @ApiResponse(responseCode = "200", description = "Ranked job matches", content = @Content(examples = @ExampleObject(value = "[{\"id\":81,\"jobId\":7,\"score\":82,\"breakdown\":{\"skills\":90,\"seniority\":80,\"location\":100,\"salary\":50,\"skillsWeight\":55,\"seniorityWeight\":20,\"locationWeight\":15,\"salaryWeight\":10},\"matchedSkills\":[\"Java\"],\"missingSkills\":[\"Kubernetes\"],\"explanation\":\"Matched 1 of 2 listed skills.\"}]")))
    @GetMapping
    public List<JobMatchResponse> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return matching.listMatches(user.id());
    }

    @GetMapping("/recommendations")
    public List<RecommendationHistoryResponse> recommendationHistory(@AuthenticationPrincipal AuthenticatedUser user) {
        return recommendations.history(user.id());
    }

    @Operation(summary = "Read matching preferences", description = "Reads the signed-in user's location, remote-work, and salary preferences.")
    @ApiResponse(responseCode = "200", description = "Caller-owned preferences", content = @Content(examples = @ExampleObject(value = "{\"preferredLocation\":\"Bengaluru\",\"remotePreference\":\"ANY\",\"minSalary\":1200000}")))
    @GetMapping("/preferences")
    public MatchPreferencesResponse preferences(@AuthenticationPrincipal AuthenticatedUser user) {
        return matching.preferences(user.id());
    }

    @Operation(summary = "Update matching preferences", description = "Saves preferences for this account and refreshes its scores.")
    @ApiResponse(responseCode = "200", description = "Updated preferences", content = @Content(examples = @ExampleObject(value = "{\"preferredLocation\":\"Bengaluru\",\"remotePreference\":\"REMOTE_ONLY\",\"minSalary\":1200000}")))
    @ApiResponse(responseCode = "400", description = "Invalid remote preference, location, or salary")
    @PutMapping("/preferences")
    public MatchPreferencesResponse updatePreferences(@AuthenticationPrincipal AuthenticatedUser user,
                                                       @Valid @RequestBody MatchPreferencesRequest request) {
        return matching.updatePreferences(user.id(), request);
    }
}
