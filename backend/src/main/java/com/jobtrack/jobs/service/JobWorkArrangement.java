package com.jobtrack.jobs.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Locale;
import java.util.regex.Pattern;

/** Normalizes the provider's workplace hints so the UI can offer distinct filters. */
public final class JobWorkArrangement {
    private static final Pattern HYBRID_TEXT = Pattern.compile(
            "\\bhybrid(?:\\s+(?:work|workplace|schedule|role|position|model))?\\b|\\b(?:work|schedule|role|position)\\s+is\\s+hybrid\\b",
            Pattern.CASE_INSENSITIVE);

    private JobWorkArrangement() { }

    public static String from(JsonNode row) {
        String workplace = row == null ? "" : firstText(row, "work_arrangement", "job_workplace_type", "job_workplace", "workplace_type")
                .toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if ((row != null && row.path("job_is_hybrid").asBoolean(false)) || workplace.contains("HYBRID")) return "HYBRID";
        if ((row != null && row.path("job_is_remote").asBoolean(false)) || workplace.contains("REMOTE")) return "REMOTE";
        String description = row == null ? "" : row.path("job_description").asText("");
        String title = row == null ? "" : row.path("job_title").asText("");
        if (HYBRID_TEXT.matcher(title + "\n" + description).find()) return "HYBRID";
        return "ONSITE";
    }

    private static String firstText(JsonNode row, String... names) {
        for (String name : names) {
            String value = row.path(name).asText("");
            if (!value.isBlank()) return value;
        }
        return "";
    }
}
