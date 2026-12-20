package com.jobtrack.jobs.source;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class JobTextTest {
    @Test
    void stripsHtmlAndCapsProviderDescriptions() {
        assertThat(JobText.plainText("<p>Java &amp; Spring</p><script>alert(1)</script>", 100))
                .doesNotContain("<p>", "<script>").contains("Java & Spring");
        assertThat(JobText.plainText("x".repeat(100), 20)).hasSize(20);
    }

    @Test
    void dedupeHashIgnoresCaseAndWhitespace() {
        assertThat(JobText.dedupeHash("Java Engineer", "Acme", "London"))
                .isEqualTo(JobText.dedupeHash(" java  engineer ", "ACME", " london "));
        assertThat(JobText.dedupeHash("Java Engineer", "Acme", "London"))
                .isNotEqualTo(JobText.dedupeHash("Java Engineer", "Other Corp", "London"));
    }
}
