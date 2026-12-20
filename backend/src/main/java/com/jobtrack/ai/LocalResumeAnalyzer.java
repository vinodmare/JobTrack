package com.jobtrack.ai;

import com.jobtrack.resume.analysis.dto.ResumeAnalysisReport;
import com.jobtrack.resume.service.ParsedResume;
import com.jobtrack.resume.service.ResumeParser;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Estimates resume quality from extracted text and recognized skills without a network call. */
@Component
public class LocalResumeAnalyzer {
    public static final String VERSION = "resume-local-v1";
    private static final Pattern SUMMARY = heading("summary|profile|objective|professional summary");
    private static final Pattern EXPERIENCE = heading("experience|work experience|professional experience|employment history");
    private static final Pattern EDUCATION = heading("education");
    private static final Pattern SKILLS = heading("skills|technical skills|core competencies");
    private static final Pattern PROJECTS = heading("projects");
    private static final Pattern ACTION = Pattern.compile(
            "(?i)\\b(built|developed|implemented|created|designed|delivered|improved|reduced|increased|automated|led|managed|launched|optimized|maintained)\\b");
    private static final Pattern METRIC = Pattern.compile(
            "(?i)\\b\\d+(?:\\.\\d+)?\\s*(?:%|x\\b|ms\\b|seconds?\\b|hours?\\b|users?\\b|customers?\\b|requests?\\b|projects?\\b)");
    private static final Pattern BULLET = Pattern.compile("^\\s*[-*•▪◦‣]\\s+");
    private final ResumeParser parser;

    public LocalResumeAnalyzer(ResumeParser parser) { this.parser = parser; }

    public ResumeAnalysisReport analyze(String resume, String targetRole, String jobDescription) {
        ParsedResume parsed = parser.parseStoredText(resume == null ? "" : resume);
        String text = parsed.contactStrippedText();
        List<String> lines = text.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        int words = text.isBlank() ? 0 : text.strip().split("\\s+").length;
        boolean summary = SUMMARY.matcher(text).find();
        boolean experience = EXPERIENCE.matcher(text).find();
        boolean education = EDUCATION.matcher(text).find();
        boolean skillsSection = SKILLS.matcher(text).find();
        boolean projects = PROJECTS.matcher(text).find();
        boolean bullets = lines.stream().anyMatch(line -> BULLET.matcher(line).find());
        int actionLines = (int) lines.stream().filter(line -> ACTION.matcher(line).find()).count();
        int metricLines = (int) lines.stream().filter(line -> ACTION.matcher(line).find() && METRIC.matcher(line).find()).count();
        int longLines = (int) lines.stream().filter(line -> line.split("\\s+").length > 40).count();

        List<String> detected = parsed.skills().stream().limit(40).toList();
        Set<String> resumeSkills = new HashSet<>(parsed.skills());
        List<String> required = parser.extractSkills(jobDescription).stream().limit(40).toList();
        List<String> matched = required.stream().filter(resumeSkills::contains).toList();
        List<String> missing = required.stream().filter(skill -> !resumeSkills.contains(skill)).toList();

        int structure = 25 * ((summary ? 1 : 0) + (experience ? 1 : 0) + (education ? 1 : 0) + (skillsSection ? 1 : 0));
        int impact = words == 0 ? 0 : clamp(15 + Math.min(actionLines, 4) * 10 + Math.min(metricLines, 3) * 15);
        int clarity = words == 0 ? 0 : clamp(30 + (words >= 100 ? 25 : words >= 40 ? 10 : 0)
                + (summary ? 15 : 0) + (bullets ? 15 : 0) - Math.min(longLines, 3) * 5);
        int keywords = required.isEmpty() ? clamp(detected.size() * 15) : percent(matched.size(), required.size());
        int formatting = words == 0 ? 0 : clamp(25 + (words >= 100 ? 20 : words >= 40 ? 10 : 0)
                + (bullets ? 15 : 0) + Math.round(structure * 0.4f));
        int ats = clamp(Math.round(keywords * 0.5f + formatting * 0.3f + structure * 0.2f));
        int overall = clamp(Math.round(impact * 0.25f + clarity * 0.2f + keywords * 0.25f
                + formatting * 0.15f + structure * 0.15f));

        List<String> strengths = new ArrayList<>();
        List<String> weaknesses = new ArrayList<>();
        List<String> actions = new ArrayList<>();
        if (!detected.isEmpty()) strengths.add("Recognized skills include " + String.join(", ", detected.stream().limit(5).toList()) + ".");
        if (experience) strengths.add("An experience heading was detected.");
        if (skillsSection) strengths.add("A skills heading was detected.");
        if (metricLines > 0) strengths.add("Some action statements include measurable details.");
        if (bullets) strengths.add("Bullet markers were detected in the extracted text.");
        if (strengths.isEmpty()) strengths.add("The resume contains extractable text for review.");

        if (!summary) {
            weaknesses.add("No explicit summary heading was detected.");
            actions.add("Consider a short summary naming your target role and relevant experience.");
        }
        if (!experience) {
            weaknesses.add("No standard experience heading was detected.");
            actions.add("Use an Experience heading and list roles, dates and responsibilities if applicable.");
        }
        if (!education) actions.add("Use an Education heading for relevant qualifications if applicable.");
        if (!skillsSection) actions.add("Consider a Skills section with tools you can demonstrate.");
        if (detected.isEmpty()) weaknesses.add("No skills from the local vocabulary were recognized.");
        if (metricLines == 0) {
            weaknesses.add("No action statements with recognized metrics were detected.");
            actions.add("Add verified outcomes to experience bullets where you have them.");
        }
        if (longLines > 0) actions.add("Split long lines into shorter, focused statements.");
        if (!missing.isEmpty()) {
            weaknesses.add("Some recognized job-description skills were not found in the resume.");
            actions.add("Review the missing job keywords. Add only skills you actually have.");
        }
        if (weaknesses.isEmpty()) weaknesses.add("Review the wording against the target role for details these text rules cannot assess.");
        if (actions.isEmpty()) actions.add("Review each bullet for a clear action, context and verifiable result.");

        ResumeAnalysisReport.SectionFeedback feedback = new ResumeAnalysisReport.SectionFeedback(
                section(summary, "summary", "Keep it focused on your target role and relevant evidence."),
                section(experience, "experience", "List roles, dates, actions and verified results."),
                section(education, "education", "List relevant qualifications and institutions."),
                section(skillsSection, "skills", "Group skills you can demonstrate in your work."),
                section(projects, "projects", "Include relevant projects and your specific contribution when useful."));
        ResumeAnalysisReport.JobMatch match = required.isEmpty() ? null
                : new ResumeAnalysisReport.JobMatch(percent(matched.size(), required.size()), matched, missing,
                "Matched " + matched.size() + " of " + required.size() + " recognized job skills in the extracted text.");
        String reportSummary = "Local text review recognized " + detected.size() + " skills and "
                + (structure / 25) + " of 4 common section headings. Scores are estimates based on text signals."
                + (jobDescription != null && !jobDescription.isBlank() && required.isEmpty()
                ? " No job-description skills matched the local vocabulary, so no job match was calculated." : "");
        return new ResumeAnalysisReport(overall, ats, reportSummary, detected, parsed.estimatedYearsExperience(), feedback,
                List.copyOf(actions), match, new ResumeAnalysisReport.SubScores(impact, clarity, keywords, formatting, structure),
                List.copyOf(strengths), List.copyOf(weaknesses), rewriteExamples(lines), missing.stream().limit(20).toList(), targetRole);
    }

    private static List<ResumeAnalysisReport.Suggestion> rewriteExamples(List<String> lines) {
        return lines.stream().filter(line -> ACTION.matcher(line).find() && !METRIC.matcher(line).find())
                .map(line -> BULLET.matcher(line).replaceFirst("").strip())
                .filter(line -> line.length() >= 15 && line.length() <= 500).limit(3)
                .map(line -> new ResumeAnalysisReport.Suggestion(line,
                        line.replaceFirst("[.!?]+$", "") + ", resulting in [verified outcome].",
                        "Example template. Replace the bracketed text with a result you can verify.")).toList();
    }

    private static String section(boolean found, String name, String advice) {
        return (found ? "A " + name + " heading was detected. " : "No standard " + name + " heading was detected. ") + advice;
    }

    private static Pattern heading(String alternatives) {
        return Pattern.compile("(?im)^\\h*(?:" + alternatives + ")\\h*:?\\h*$");
    }

    private static int percent(int part, int total) { return total == 0 ? 0 : Math.round(100f * part / total); }
    private static int clamp(int score) { return Math.max(0, Math.min(100, score)); }
}
