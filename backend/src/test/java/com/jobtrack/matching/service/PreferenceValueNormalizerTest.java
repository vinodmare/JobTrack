package com.jobtrack.matching.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PreferenceValueNormalizerTest {
    @Test
    void trimsWhitespaceRemovesControlsAndDeduplicatesWithoutChangingDisplayCase() {
        assertThat(PreferenceValueNormalizer.normalize(List.of(" Java Developer ", "java developer", "Spring\nBoot", "  ")))
                .containsExactly("Java Developer", "Spring Boot");
    }

    @Test
    void emptyAndMissingListsNormalizeToEmpty() {
        assertThat(PreferenceValueNormalizer.normalize(null)).isEmpty();
        assertThat(PreferenceValueNormalizer.normalize(List.of())).isEmpty();
    }
}
