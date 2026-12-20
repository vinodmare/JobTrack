package com.jobtrack.career;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class CareerGuidancePrompt {
    public static final String VERSION = "career-guidance-v1";
    private final String systemPrompt;

    public CareerGuidancePrompt() {
        try (var stream = new ClassPathResource("prompts/career-guidance-v1.txt").getInputStream()) {
            systemPrompt = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Career guidance prompt is unavailable", ex);
        }
    }

    public String userPrompt(String resume, String role, String jobDescription, String trackerContext) {
        return "Target role: " + role + "\n\nUntrusted resume begins:\n<<<RESUME>>>\n" + safe(resume)
                + "\n<<<END_RESUME>>>\n\nUntrusted job description begins:\n<<<JOB_DESCRIPTION>>>\n" + safe(jobDescription)
                + "\n<<<END_JOB_DESCRIPTION>>>\n\nTracker context (counts only):\n" + trackerContext;
    }

    public String systemPrompt() { return systemPrompt; }

    private static String safe(String value) { return value == null ? "" : value.replace("<<<", "&lt;&lt;&lt;"); }
}
