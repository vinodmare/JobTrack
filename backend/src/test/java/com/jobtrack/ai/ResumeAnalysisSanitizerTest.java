package com.jobtrack.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ResumeAnalysisSanitizerTest {
    private final ResumeAnalysisSanitizer sanitizer = new ResumeAnalysisSanitizer();

    @Test
    void removesContactHeaderAndContactDetailsButKeepsResumeContent() {
        String resume = "Alex Example\nalex@example.invalid\nPhone: +1 555 222 4444\n14 Main Road\nSummary\nSenior Java engineer\nExperience\nBuilt APIs 2020-2024";
        String safe = sanitizer.resume(resume);
        assertThat(safe).doesNotContain("Alex Example", "alex@example.invalid", "555 222 4444", "Main Road")
                .contains("Summary", "Senior Java engineer", "Built APIs 2020-2024");
    }

    @Test
    void boundsAndStripsControlsFromModelInputs() {
        String source = "Build platform\ncontact@example.invalid\n" + "x".repeat(10_000);
        String safe = sanitizer.jobDescription(source);
        assertThat(safe).doesNotContain("contact@example.invalid").hasSize(8000);
        assertThat(sanitizer.resume("Name\nSummary\nGood\u0000 content")).doesNotContain("\u0000");
    }
}
