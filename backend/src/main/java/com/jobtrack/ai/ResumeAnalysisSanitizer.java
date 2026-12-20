package com.jobtrack.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Removes contact lines and the leading name/contact block before any external provider call. */
@Component
public class ResumeAnalysisSanitizer {
    private static final int MAX_RESUME_CHARS = 20_000;
    private static final int MAX_JOB_CHARS = 8_000;
    private static final Pattern EMAIL = Pattern.compile("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(?:\\+?\\d[\\s().-]*){7,}(?!\\d)");
    private static final Pattern PHONE_LABEL = Pattern.compile("(?i)\\b(?:phone|mobile|cell|telephone|tel|fax)\\b");
    private static final Pattern ADDRESS = Pattern.compile("(?i)\\b(?:address|street|avenue|road|apartment|postal code|zip code)\\b");
    private static final Pattern POSTAL = Pattern.compile("(?<!\\d)\\d{5,6}(?:-\\d{4})?(?!\\d)");
    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)\\S+");
    private static final Pattern HEADING = Pattern.compile("(?i)^(summary|profile|objective|professional summary|experience|work experience|professional experience|employment history|skills|technical skills|core competencies|education|certifications|projects|awards|publications)\\s*:*$");

    public String resume(String input) {
        List<String> lines = cleanLines(input);
        int firstSection = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (HEADING.matcher(lines.get(i).strip()).matches()) { firstSection = i; break; }
        }
        // A resume without section headings still has a common name/contact header on line one.
        if (firstSection > 0) lines = new ArrayList<>(lines.subList(firstSection, lines.size()));
        else if (firstSection < 0 && !lines.isEmpty()) lines = new ArrayList<>(lines.subList(1, lines.size()));
        return String.join("\n", lines).strip().substring(0, Math.min(MAX_RESUME_CHARS, String.join("\n", lines).strip().length()));
    }

    public String jobDescription(String input) {
        List<String> lines = cleanLines(input);
        String clean = String.join("\n", lines).strip();
        return clean.substring(0, Math.min(MAX_JOB_CHARS, clean.length()));
    }

    private static List<String> cleanLines(String input) {
        if (input == null || input.isBlank()) return List.of();
        List<String> result = new ArrayList<>();
        for (String source : input.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "").split("\\R")) {
            String line = source.strip();
            String phoneSearch = line.replaceAll("(?i)\\b(?:19|20)\\d{2}\\s*[-–—]\\s*(?:(?:19|20)\\d{2}|present|current)\\b", " ");
            if (EMAIL.matcher(line).find() || PHONE.matcher(phoneSearch).find() || PHONE_LABEL.matcher(line).find()
                    || ADDRESS.matcher(line).find() || POSTAL.matcher(line).find() || URL.matcher(line).find()) continue;
            if (!line.isEmpty()) result.add(line);
        }
        return result;
    }
}
