package com.jobtrack.matching.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

final class PreferenceValueNormalizer {
    private PreferenceValueNormalizer() { }

    static List<String> normalize(List<String> values) {
        if (values == null || values.isEmpty()) return List.of();
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        List<String> normalized = new ArrayList<>();
        for (String value : values) {
            if (value == null) continue;
            String clean = value.replaceAll("[\\p{Cntrl}]", " ").replaceAll("\\s+", " ").strip();
            String key = clean.toLowerCase(Locale.ROOT);
            if (!clean.isBlank() && seen.add(key)) normalized.add(clean);
        }
        return List.copyOf(normalized);
    }
}
