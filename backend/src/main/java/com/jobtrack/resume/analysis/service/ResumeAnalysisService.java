package com.jobtrack.resume.analysis.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtrack.ai.AnalysisCache;
import com.jobtrack.ai.AnalysisUnavailableException;
import com.jobtrack.ai.InvalidAnalysisException;
import com.jobtrack.ai.InvalidLlmResponseException;
import com.jobtrack.ai.LlmClient;
import com.jobtrack.ai.LlmProviderException;
import com.jobtrack.ai.LocalResumeAnalyzer;
import com.jobtrack.ai.LlmRequest;
import com.jobtrack.ai.LlmResult;
import com.jobtrack.ai.ResumeAnalysisPrompt;
import com.jobtrack.ai.ResumeAnalysisSanitizer;
import com.jobtrack.ai.UserAnalysisQuota;
import com.jobtrack.resume.analysis.dto.ResumeAnalysisReport;
import com.jobtrack.resume.analysis.dto.ResumeAnalysisRequest;
import com.jobtrack.resume.analysis.dto.ResumeAnalysisResponse;
import com.jobtrack.resume.analysis.entity.ResumeAnalysis;
import com.jobtrack.resume.entity.Resume;
import com.jobtrack.resume.repository.ResumeRepository;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import com.jobtrack.exception.NotFoundException;

@Service
public class ResumeAnalysisService {
    private static final Logger log = LoggerFactory.getLogger(ResumeAnalysisService.class);
    private final ResumeRepository resumes;
    private final ResumeAnalysisPersistence persistence;
    private final LlmClient llm;
    private final AnalysisCache cache;
    private final ResumeAnalysisPrompt prompt;
    private final ResumeAnalysisSanitizer sanitizer;
    private final UserAnalysisQuota quota;
    private final Validator validator;
    private final ObjectMapper mapper;
    private com.jobtrack.notification.email.MailQueueService mailQueue;

    public ResumeAnalysisService(ResumeRepository resumes, ResumeAnalysisPersistence persistence, LlmClient llm,
                                 AnalysisCache cache, ResumeAnalysisPrompt prompt, ResumeAnalysisSanitizer sanitizer,
                                 UserAnalysisQuota quota, Validator validator, ObjectMapper mapper) {
        this.resumes = resumes;
        this.persistence = persistence;
        this.llm = llm;
        this.cache = cache;
        this.prompt = prompt;
        this.sanitizer = sanitizer;
        this.quota = quota;
        this.validator = validator;
        this.mapper = mapper;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setMailQueue(com.jobtrack.notification.email.MailQueueService mailQueue) { this.mailQueue = mailQueue; }

    public ResumeAnalysisResponse analyze(long userId, long resumeId, ResumeAnalysisRequest request) {
        Resume resume = ownedResume(userId, resumeId);
        ResumeAnalysisRequest input = request == null ? new ResumeAnalysisRequest(null, null) : request;
        String safeResume = llm.usesLocalResumeAnalysis()
                ? java.util.Objects.requireNonNullElse(resume.getParsedText(), "")
                : sanitizer.resume(resume.getParsedText());
        String safeJob = sanitizer.jobDescription(input.jobDescription());
        String role = cleanRole(sanitizer.jobDescription(input.targetRole()));
        String cacheContent = safeResume + "\n---TARGET---\n" + (role == null ? "" : role)
                + "\n---JOB---\n" + safeJob;
        String model = llm.modelName();
        String version = llm.usesLocalResumeAnalysis() ? LocalResumeAnalyzer.VERSION : ResumeAnalysisPrompt.VERSION;
        String cacheKey = sha256(cacheContent + "\n" + version + "\n" + model);
        AnalysisCache.CachedAnalysis cached = cache.get(cacheKey).orElse(null);
        boolean hit = cached != null;
        if (!hit && !llm.usesLocalResumeAnalysis()) quota.acquire(userId);
        AnalysisCache.CachedAnalysis result = hit ? cached : generate(safeResume, role, safeJob);
        if (!hit) cache.put(cacheKey, result);

        ResumeAnalysis saved = persistence.save(userId, resumeId, result, version, hit);
        if (mailQueue != null && !hit) {
            mailQueue.enqueue(userId, "RESUME_ACTIVITY", "Your resume analysis is ready",
                    "Your resume analysis for " + (role == null ? "your profile" : role) + " is ready. Review your strengths and action plan in JobTrack.",
                    "resume-analysis:" + saved.getId());
            if (!llm.usesLocalResumeAnalysis() && result.report().jobMatch() != null
                    && result.report().jobMatch().score() == 100 && safeJob.length() > 0) {
                String title = role == null ? "the target role" : role;
                String company = input.company() == null || input.company().isBlank() ? "the employer" : input.company().strip();
                boolean hasApplyLink = input.applyUrl() != null && input.applyUrl().matches("(?i)^https?://[^\\s]+$");
                String link = hasApplyLink ? "\nApply: " + input.applyUrl() : "";
                String jobIdentity = hasApplyLink ? input.applyUrl().strip().toLowerCase(java.util.Locale.ROOT)
                        : company + "\n" + title + "\n" + safeJob;
                String key = "perfect-match:" + resumeId + ":" + sha256(jobIdentity).substring(0, 32);
                String message = "Your resume matched " + title + " at " + company + " at 100%. Matched skills: "
                        + String.join(", ", result.report().jobMatch().matchedSkills()) + link;
                if (hasApplyLink) mailQueue.enqueue(userId, "PERFECT_MATCH", "A 100% resume match in JobTrack",
                        message, key, "Apply now", input.applyUrl());
                else mailQueue.enqueue(userId, "PERFECT_MATCH", "A 100% resume match in JobTrack", message, key);
            }
        }
        int usedInputTokens = hit ? 0 : result.inputTokens();
        int usedOutputTokens = hit ? 0 : result.outputTokens();
        long latency = hit ? 0 : result.providerLatencyMs();
        log.info("Resume analysis completed: model={}, inputTokens={}, outputTokens={}, latencyMs={}, cached={}",
                result.model(), usedInputTokens, usedOutputTokens, latency, hit);
        return response(saved);
    }

    public List<ResumeAnalysisResponse> history(long userId, long resumeId) {
        ownedResume(userId, resumeId);
        return persistence.history(userId, resumeId).stream()
                .map(this::response).toList();
    }

    private AnalysisCache.CachedAnalysis generate(String safeResume, String role, String safeJob) {
        LlmRequest request = new LlmRequest(prompt.systemPrompt(), prompt.userPrompt(safeResume, role, safeJob), llm.modelName());
        for (int attempt = 0; attempt < 2; attempt++) {
            long started = System.nanoTime();
            try {
                LlmResult<ResumeAnalysisReport> generated = llm.analyzeResume(request, safeResume, role, safeJob);
                if (generated == null || generated.value() == null) throw new InvalidAnalysisException();
                Set<?> violations = validator.validate(generated.value());
                if (!violations.isEmpty()) throw new InvalidAnalysisException();
                long elapsed = Math.max(0, (System.nanoTime() - started) / 1_000_000);
                return new AnalysisCache.CachedAnalysis(generated.value(), generated.inputTokens(), generated.outputTokens(),
                        generated.model() == null || generated.model().isBlank() ? llm.modelName() : generated.model(), elapsed);
            } catch (InvalidLlmResponseException | InvalidAnalysisException ex) {
                if (attempt == 1) {
                    log.warn("Resume analysis returned invalid JSON after retry");
                    throw new AnalysisUnavailableException(ex);
                }
            } catch (LlmProviderException ex) {
                log.warn("Resume analysis provider failed: HTTP status={}, code={}", ex.status(), ex.providerCode());
                throw new AnalysisUnavailableException(ex);
            } catch (RuntimeException ex) {
                log.warn("Resume analysis provider failed: type={}", ex.getClass().getSimpleName());
                throw new AnalysisUnavailableException(ex);
            }
        }
        throw new AnalysisUnavailableException(new IllegalStateException("No valid analysis was generated"));
    }

    private Resume ownedResume(long userId, long resumeId) {
        return resumes.findByIdAndUserId(resumeId, userId)
                .orElseThrow(() -> new NotFoundException("Resume not found"));
    }

    private ResumeAnalysisResponse response(ResumeAnalysis row) {
        try {
            ResumeAnalysisReport report = row.getReportJson() == null
                    ? new ResumeAnalysisReport(row.getOverallScore(), row.getFormattingAtsScore(),
                    "Analysis report from an earlier version.", List.of(), null,
                    new ResumeAnalysisReport.SectionFeedback("Review summary.", "Review experience.", "Review education.", "Review skills.", "Review projects."),
                    List.of(), null, new ResumeAnalysisReport.SubScores(row.getImpactScore(), row.getClarityScore(), row.getKeywordsScore(), row.getFormattingAtsScore(), row.getStructureScore()),
                    mapper.readValue(row.getStrengthsJson(), mapper.getTypeFactory().constructCollectionType(List.class, String.class)),
                    mapper.readValue(row.getWeaknessesJson(), mapper.getTypeFactory().constructCollectionType(List.class, String.class)),
                    mapper.readValue(row.getSuggestionsJson(), mapper.getTypeFactory().constructCollectionType(List.class, ResumeAnalysisReport.Suggestion.class)),
                    mapper.readValue(row.getMissingKeywordsJson(), mapper.getTypeFactory().constructCollectionType(List.class, String.class)), row.getTargetRole())
                    : mapper.readValue(row.getReportJson(), ResumeAnalysisReport.class);
            return new ResumeAnalysisResponse(row.getId(), row.getResumeId(), report.overallScore(), report.atsScore(),
                    report.summary(), report.skillsDetected(), report.experienceYears(), report.sectionFeedback(),
                    report.improvementSuggestions(), report.jobMatch(), report.subScores(), report.strengths(), report.weaknesses(),
                    report.suggestions(), report.missingKeywords(), report.targetRole(), row.getPromptVersion(), row.getModel(), row.getInputTokens(),
                    row.getOutputTokens(), row.getLatencyMs(), row.isCached(), row.getCreatedAt());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Stored analysis could not be read", ex);
        }
    }

    private static String cleanRole(String role) {
        if (role == null) return null;
        String clean = role.replaceAll("[\\p{Cntrl}]", "").strip();
        return clean.isEmpty() ? null : clean;
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
