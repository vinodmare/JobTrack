package com.jobtrack.resume.service;

import com.jobtrack.exception.BadRequestException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

/** Extracts resume text and a small deterministic summary without sending it to an AI service. */
@Component
public class ResumeParser {

    private static final int MAX_PAGES = 10;
    private static final int MAX_TEXT_CHARACTERS = 200_000;
    private static final Pattern EMAIL = Pattern.compile("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(?:\\+?\\d[\\s().-]*){7,}(?!\\d)");
    private static final Pattern PHONE_LABEL = Pattern.compile("(?i)\\b(?:phone|mobile|cell|telephone|tel|fax)\\b");
    private static final Pattern YEAR_RANGE = Pattern.compile("(?i)\\b(?:19|20)\\d{2}\\s*[-–—]\\s*(?:(?:19|20)\\d{2}|present|current)\\b");
    private static final Pattern ADDRESS = Pattern.compile("(?i)\\b(?:address|street|avenue|road|apartment|postal code|zip code)\\b");
    private static final Pattern POSTAL_CODE = Pattern.compile("(?<!\\d)\\d{5,6}(?:-\\d{4})?(?!\\d)");
    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)\\S+");
    private static final Pattern YEARS = Pattern.compile("(?i)\\b(\\d{1,2}(?:\\.\\d+)?)\\s*\\+?\\s*(?:years?|yrs?)\\b");

    private static final Map<String, String> SECTION_HEADINGS = Map.ofEntries(
            Map.entry("summary", "Summary"), Map.entry("profile", "Summary"),
            Map.entry("objective", "Summary"), Map.entry("professional summary", "Summary"),
            Map.entry("experience", "Experience"), Map.entry("work experience", "Experience"),
            Map.entry("professional experience", "Experience"), Map.entry("employment history", "Experience"),
            Map.entry("skills", "Skills"), Map.entry("technical skills", "Skills"),
            Map.entry("core competencies", "Skills"), Map.entry("education", "Education"),
            Map.entry("certifications", "Certifications"), Map.entry("projects", "Projects"),
            Map.entry("awards", "Awards"), Map.entry("publications", "Publications"));

    private final List<String> skillsTaxonomy;

    public ResumeParser(ResourceLoader resourceLoader) {
        Resource resource = resourceLoader.getResource("classpath:resume/skills-taxonomy.txt");
        try (InputStream stream = resource.getInputStream()) {
            this.skillsTaxonomy = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)
                    .lines().map(String::trim).filter(line -> !line.isBlank()).toList();
        } catch (IOException ex) {
            throw new IllegalStateException("Resume skills taxonomy is unavailable", ex);
        }
    }

    public ParsedResume parse(byte[] bytes) {
        if (bytes == null || bytes.length < 5 || bytes[0] != '%' || bytes[1] != 'P'
                || bytes[2] != 'D' || bytes[3] != 'F') {
            throw new BadRequestException("The file does not contain a PDF document", "file");
        }

        PDDocument document;
        try {
            document = Loader.loadPDF(bytes);
        } catch (InvalidPasswordException ex) {
            throw new BadRequestException("Encrypted PDFs are not supported", "file");
        } catch (IOException | RuntimeException ex) {
            throw new BadRequestException("The PDF is corrupt or cannot be read", "file");
        }

        try (document) {
            if (document.isEncrypted()) throw new BadRequestException("Encrypted PDFs are not supported", "file");
            int pages = document.getNumberOfPages();
            if (pages < 1 || pages > MAX_PAGES) {
                throw new BadRequestException("The PDF must contain between 1 and 10 pages", "file");
            }
            String extracted;
            try {
                extracted = new PDFTextStripper().getText(document);
            } catch (IOException | RuntimeException ex) {
                throw new BadRequestException("The PDF text could not be extracted", "file");
            }
            String text = stripContactInformation(extracted);
            if (text.isBlank()) throw new BadRequestException("This PDF contains no extractable text", "file");
            if (text.length() > MAX_TEXT_CHARACTERS) text = text.substring(0, MAX_TEXT_CHARACTERS);
            return summarize(text);
        } catch (IOException ex) {
            throw new BadRequestException("The PDF could not be closed after parsing", "file");
        }
    }

    public ParsedResume parse(String filename, byte[] bytes) {
        String name = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (name.endsWith(".pdf")) return parse(bytes);
        if (!name.endsWith(".docx")) throw new BadRequestException("Only PDF and DOCX files are supported", "file");
        if (bytes == null || bytes.length < 4 || bytes[0] != 'P' || bytes[1] != 'K')
            throw new BadRequestException("The file does not contain a valid DOCX document", "file");
        String extracted;
        try (XWPFDocument document = new XWPFDocument(new java.io.ByteArrayInputStream(bytes));
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            extracted = extractor.getText();
        } catch (IOException | RuntimeException ex) {
            throw new BadRequestException("The DOCX is corrupt or cannot be read", "file");
        }
        String text = stripContactInformation(extracted);
        if (text.isBlank()) throw new BadRequestException("This DOCX contains no extractable text", "file");
        if (text.length() > MAX_TEXT_CHARACTERS) text = text.substring(0, MAX_TEXT_CHARACTERS);
        return summarize(text);
    }

    public ParsedResume parseStoredText(String text) {
        return summarize(stripContactInformation(text));
    }

    /** Reuses the curated resume taxonomy to identify skills in a provider job listing. */
    public List<String> extractSkills(String text) {
        String searchable = text == null ? "" : text.toLowerCase(Locale.ROOT);
        List<String> skills = new ArrayList<>();
        for (String skill : skillsTaxonomy) {
            Pattern pattern = Pattern.compile("(?<![\\p{Alnum}])" + Pattern.quote(skill.toLowerCase(Locale.ROOT)) + "(?![\\p{Alnum}])");
            if (pattern.matcher(searchable).find()) skills.add(skill);
        }
        return List.copyOf(skills);
    }

    private ParsedResume summarize(String text) {
        Map<String, List<String>> mutableSections = new LinkedHashMap<>();
        String current = "Summary";
        for (String sourceLine : text.split("\\R")) {
            String line = sourceLine.trim();
            if (line.isEmpty()) continue;
            String heading = line.replaceAll("[:\\s]+$", "").toLowerCase(Locale.ROOT);
            String canonical = SECTION_HEADINGS.get(heading);
            if (canonical != null) {
                current = canonical;
                mutableSections.computeIfAbsent(current, ignored -> new ArrayList<>());
            } else {
                mutableSections.computeIfAbsent(current, ignored -> new ArrayList<>()).add(line);
            }
        }
        Map<String, List<String>> sections = new LinkedHashMap<>();
        mutableSections.forEach((name, lines) -> sections.put(name, List.copyOf(lines)));

        List<String> skills = extractSkills(text);

        Integer years = null;
        Matcher yearsMatcher = YEARS.matcher(text);
        while (yearsMatcher.find()) {
            int candidate = (int) Math.ceil(Double.parseDouble(yearsMatcher.group(1)));
            if (candidate <= 50) years = years == null ? candidate : Math.max(years, candidate);
        }
        return new ParsedResume(text, Collections.unmodifiableMap(sections), List.copyOf(skills), years,
                List.copyOf(sections.getOrDefault("Education", List.of())));
    }

    private static String stripContactInformation(String source) {
        StringBuilder result = new StringBuilder();
        for (String line : source.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "").split("\\R")) {
            String phoneSearch = YEAR_RANGE.matcher(line).replaceAll(" ");
            if (EMAIL.matcher(line).find() || PHONE.matcher(phoneSearch).find() || PHONE_LABEL.matcher(line).find()
                    || ADDRESS.matcher(line).find() || POSTAL_CODE.matcher(line).find()
                    || URL.matcher(line).find()) continue;
            String cleaned = line.strip();
            if (!cleaned.isEmpty()) result.append(cleaned).append('\n');
        }
        return result.toString().strip();
    }
}
