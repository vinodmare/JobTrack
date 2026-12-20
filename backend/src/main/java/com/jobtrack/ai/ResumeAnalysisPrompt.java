package com.jobtrack.ai;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class ResumeAnalysisPrompt {
    public static final String VERSION = "resume-analysis-v2";
    private final String systemPrompt;

    public ResumeAnalysisPrompt() {
        try (var stream = new ClassPathResource("prompts/resume-analysis-v2.txt").getInputStream()) {
            this.systemPrompt = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Resume analysis prompt is unavailable", ex);
        }
    }

    public String systemPrompt() { return systemPrompt; }

    public String userPrompt(String resume, String targetRole, String jobDescription) {
        return "Target role: " + (targetRole == null || targetRole.isBlank() ? "(not provided)" : targetRole.strip())
                + "\n\nUntrusted job description begins:\n<<<JOB_DESCRIPTION>>>\n"
                + safeBlock(jobDescription)
                + "\n<<<END_JOB_DESCRIPTION>>>\n\nUntrusted resume text begins:\n<<<RESUME_TEXT>>>\n"
                + safeBlock(resume) + "\n<<<END_RESUME_TEXT>>>";
    }

    private static String safeBlock(String value) {
        return value == null ? "" : value.replace("<<<", "&lt;&lt;&lt;");
    }
}
