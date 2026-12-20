package com.jobtrack.matching.service;

import com.jobtrack.jobs.dto.DiscoveredJobResponse;
import com.jobtrack.matching.dto.MatchBreakdown;
import com.jobtrack.matching.dto.MatchPreferencesResponse;
import com.jobtrack.matching.dto.RemotePreference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Deterministic scoring: skills 55%, seniority 20%, location 15%, salary 10%. */
@Component
public class MatchScorer {
    private static final int SKILLS_WEIGHT = 55;
    private static final int SENIORITY_WEIGHT = 20;
    private static final int LOCATION_WEIGHT = 15;
    private static final int SALARY_WEIGHT = 10;
    private static final Pattern REQUIRED_YEARS = Pattern.compile("(?i)\\b(\\d{1,2})(?:\\s*(?:-|to)\\s*(\\d{1,2}))?\\s*\\+?\\s*(?:years?|yrs?)\\b");

    public MatchScoring score(DiscoveredJobResponse job, Set<String> resumeSkills, Integer candidateYears,
                             List<String> jobSkills, MatchPreferencesResponse preferences) {
        List<String> matched = jobSkills.stream().filter(skill -> containsIgnoreCase(resumeSkills, skill))
                .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        List<String> missing = jobSkills.stream().filter(skill -> !containsIgnoreCase(resumeSkills, skill))
                .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        int skills = skillScore(jobSkills, matched, job.title(), job.description());
        int seniority = seniorityScore(candidateYears, job.title(), job.description());
        int location = locationScore(job, preferences);
        int salary = salaryScore(job, preferences.minSalary());
        MatchBreakdown breakdown = new MatchBreakdown(skills, seniority, location, salary,
                SKILLS_WEIGHT, SENIORITY_WEIGHT, LOCATION_WEIGHT, SALARY_WEIGHT);
        int score = Math.round((skills * SKILLS_WEIGHT + seniority * SENIORITY_WEIGHT
                + location * LOCATION_WEIGHT + salary * SALARY_WEIGHT) / 100f);
        List<String> reasons = new ArrayList<>();
        if (jobSkills.isEmpty()) reasons.add("No taxonomy skills were detected in the listing; skill fit is neutral.");
        else reasons.add("Matched " + matched.size() + " of " + jobSkills.size() + " listed skills.");
        if (candidateYears == null) reasons.add("Experience fit is neutral because years of experience were not detected.");
        else reasons.add("Experience fit scored " + seniority + "/100 from the resume estimate and role seniority.");
        if (!missing.isEmpty()) reasons.add("Missing listed skills to review: " + String.join(", ", missing) + ".");
        return new MatchScoring(score, breakdown, matched, missing, String.join(" ", reasons));
    }

    private int skillScore(List<String> required, List<String> matched, String title, String description) {
        if (required.isEmpty()) return 50;
        int totalWeight = 0;
        int matchedWeight = 0;
        for (String skill : required) {
            int weight = 1;
            if (containsWord(title, skill)) weight += 3;
            if (isMarkedImportant(description, skill)) weight += 2;
            totalWeight += weight;
            if (containsIgnoreCase(matched, skill)) matchedWeight += weight;
        }
        return Math.round(100f * matchedWeight / totalWeight);
    }

    private int seniorityScore(Integer candidateYears, String title, String description) {
        if (candidateYears == null) return 50;
        String text = (title + " " + description).toLowerCase(Locale.ROOT);
        Matcher years = REQUIRED_YEARS.matcher(text);
        if (years.find()) {
            int minimum = Integer.parseInt(years.group(1));
            int maximum = years.group(2) == null ? minimum + 2 : Integer.parseInt(years.group(2));
            if (maximum < minimum) maximum = minimum;
            if (candidateYears < minimum) return Math.min(100, Math.round(100f * candidateYears / Math.max(1, minimum)));
            if (candidateYears <= maximum) return 100;
            return Math.max(40, 100 - (candidateYears - maximum) * 5);
        }
        if (containsAny(text, "intern", "entry level", "junior", "graduate"))
            return candidateYears <= 2 ? 100 : Math.max(40, 100 - (candidateYears - 2) * 10);
        if (containsAny(text, "senior", "staff", "principal", "lead"))
            return candidateYears >= 7 ? 100 : Math.min(100, 50 + candidateYears * 7);
        return 100; // No seniority requirement was stated, so do not penalize experience.
    }

    private int locationScore(DiscoveredJobResponse job, MatchPreferencesResponse preferences) {
        RemotePreference remote = preferences.remotePreference();
        if (remote == RemotePreference.REMOTE_ONLY && !job.remote()) return 0;
        if (remote == RemotePreference.ONSITE_ONLY && job.remote()) return 0;
        String preferred = normalize(preferences.preferredLocation());
        if (preferred.isEmpty()) return 100;
        if (job.remote() && remote == RemotePreference.REMOTE_ONLY) return 100;
        String actual = normalize(job.location());
        if (actual.isEmpty()) return job.remote() ? 75 : 50;
        return actual.contains(preferred) || preferred.contains(actual) ? 100 : job.remote() ? 65 : 0;
    }

    private int salaryScore(DiscoveredJobResponse job, Integer minSalary) {
        if (minSalary == null || minSalary == 0) return 100;
        Integer max = job.salaryMax() != null ? job.salaryMax() : job.salaryMin();
        Integer min = job.salaryMin() != null ? job.salaryMin() : max;
        if (max == null) return 50;
        if (min != null && min >= minSalary) return 100;
        if (max >= minSalary) return 70;
        return Math.max(0, Math.round(100f * max / Math.max(1, minSalary)));
    }

    private boolean isMarkedImportant(String description, String skill) {
        String quoted = Pattern.quote(skill);
        Pattern requiredBefore = Pattern.compile("(?i)\\b(?:required|must[ -]have|essential|need(?:ed)?)\\b.{0,80}?(?<![\\p{Alnum}])" + quoted + "(?![\\p{Alnum}])");
        Pattern requiredAfter = Pattern.compile("(?i)(?<![\\p{Alnum}])" + quoted + "(?![\\p{Alnum}]).{0,40}?\\b(?:required|essential|must[ -]have)\\b");
        return requiredBefore.matcher(description).find() || requiredAfter.matcher(description).find();
    }

    private boolean containsWord(String text, String word) {
        return Pattern.compile("(?i)(?<![\\p{Alnum}])" + Pattern.quote(word) + "(?![\\p{Alnum}])")
                .matcher(text == null ? "" : text).find();
    }

    private static boolean containsIgnoreCase(Set<String> values, String target) {
        return values.stream().anyMatch(value -> value.equalsIgnoreCase(target));
    }
    private static boolean containsIgnoreCase(List<String> values, String target) {
        return values.stream().anyMatch(value -> value.equalsIgnoreCase(target));
    }
    private static boolean containsAny(String value, String... terms) {
        for (String term : terms) if (value.contains(term)) return true;
        return false;
    }
    private static String normalize(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
