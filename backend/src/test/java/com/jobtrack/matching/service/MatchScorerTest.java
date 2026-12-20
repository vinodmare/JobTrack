package com.jobtrack.matching.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobtrack.jobs.dto.DiscoveredJobResponse;
import com.jobtrack.matching.dto.MatchPreferencesResponse;
import com.jobtrack.matching.dto.RemotePreference;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MatchScorerTest {
    private final MatchScorer scorer = new MatchScorer();

    @Test
    void requiredTitleSkillsCarryMoreWeightAndExplainGaps() {
        var job = job("Senior Java Engineer", "Java is required. SQL is nice to have.", false, "Pune", 100, 140);
        var result = scorer.score(job, Set.of("Java"), 8, List.of("Java", "SQL"), prefs("", RemotePreference.ANY, null));
        assertThat(result.matchedSkills()).containsExactly("Java");
        assertThat(result.missingSkills()).containsExactly("SQL");
        assertThat(result.breakdown().skills()).isGreaterThan(50);
        assertThat(result.explanation()).contains("Matched 1 of 2", "SQL");
    }

    @Test
    void unknownExperienceAndSalaryAreNeutralAndRankingIsStable() {
        var job = job("Backend Engineer", "Java", true, "Remote", null, null);
        var preferences = prefs("", RemotePreference.ANY, 120);
        var first = scorer.score(job, Set.of("Java"), null, List.of("Java"), preferences);
        var second = scorer.score(job, Set.of("Java"), null, List.of("Java"), preferences);
        assertThat(first).isEqualTo(second);
        assertThat(first.breakdown().seniority()).isEqualTo(50);
        assertThat(first.breakdown().salary()).isEqualTo(50);
        assertThat(first.score()).isEqualTo(85);
    }

    @Test
    void locationRemoteAndSalaryPreferencesAffectComponentScores() {
        var remote = job("Engineer", "", true, "Remote", 80, 110);
        var result = scorer.score(remote, Set.of(), 1, List.of(), prefs("Bengaluru", RemotePreference.ONSITE_ONLY, 120));
        assertThat(result.breakdown().location()).isZero();
        assertThat(result.breakdown().salary()).isEqualTo(92);
        assertThat(result.breakdown().skills()).isEqualTo(50);
    }

    private static MatchPreferencesResponse prefs(String location, RemotePreference remote, Integer salary) {
        return new MatchPreferencesResponse(location, remote, salary, null);
    }

    private static DiscoveredJobResponse job(String title, String description, boolean remote, String location,
                                             Integer min, Integer max) {
        return new DiscoveredJobResponse(1, "ARBEITNOW", "Arbeitnow", title, "Acme", location, remote,
                min, max, description, "https://jobs.example/test", Instant.EPOCH);
    }
}
