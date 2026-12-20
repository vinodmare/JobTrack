package com.jobtrack.resume.analysis.entity;

import com.jobtrack.resume.analysis.dto.ResumeAnalysisReport;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "resume_analyses")
public class ResumeAnalysis {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;
    @Column(name = "resume_id", nullable = false, updatable = false)
    private Long resumeId;
    @Column(name = "overall_score", nullable = false)
    private int overallScore;
    @Column(name = "impact_score", nullable = false)
    private int impactScore;
    @Column(name = "clarity_score", nullable = false)
    private int clarityScore;
    @Column(name = "keywords_score", nullable = false)
    private int keywordsScore;
    @Column(name = "formatting_ats_score", nullable = false)
    private int formattingAtsScore;
    @Column(name = "structure_score", nullable = false)
    private int structureScore;
    @Column(name = "strengths_json", nullable = false, columnDefinition = "longtext")
    private String strengthsJson;
    @Column(name = "weaknesses_json", nullable = false, columnDefinition = "longtext")
    private String weaknessesJson;
    @Column(name = "suggestions_json", nullable = false, columnDefinition = "longtext")
    private String suggestionsJson;
    @Column(name = "missing_keywords_json", nullable = false, columnDefinition = "longtext")
    private String missingKeywordsJson;
    @Column(name = "report_json", columnDefinition = "longtext")
    private String reportJson;
    @Column(name = "target_role", length = 255)
    private String targetRole;
    @Column(name = "prompt_version", nullable = false, length = 32)
    private String promptVersion;
    @Column(nullable = false, length = 255)
    private String model;
    @Column(name = "input_tokens", nullable = false)
    private int inputTokens;
    @Column(name = "output_tokens", nullable = false)
    private int outputTokens;
    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;
    @Column(nullable = false)
    private boolean cached;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ResumeAnalysis() { }

    public ResumeAnalysis(long userId, long resumeId, ResumeAnalysisReport report, String strengthsJson,
                          String weaknessesJson, String suggestionsJson, String missingKeywordsJson,
                          String reportJson, String promptVersion, String model, int inputTokens, int outputTokens,
                          long latencyMs, boolean cached) {
        this.userId = userId;
        this.resumeId = resumeId;
        this.overallScore = report.overallScore();
        this.impactScore = report.subScores().impact();
        this.clarityScore = report.subScores().clarity();
        this.keywordsScore = report.subScores().keywords();
        this.formattingAtsScore = report.subScores().formattingAts();
        this.structureScore = report.subScores().structure();
        this.strengthsJson = strengthsJson;
        this.weaknessesJson = weaknessesJson;
        this.suggestionsJson = suggestionsJson;
        this.missingKeywordsJson = missingKeywordsJson;
        this.reportJson = reportJson;
        this.targetRole = report.targetRole();
        this.promptVersion = promptVersion;
        this.model = model;
        this.inputTokens = Math.max(0, inputTokens);
        this.outputTokens = Math.max(0, outputTokens);
        this.latencyMs = Math.max(0, latencyMs);
        this.cached = cached;
    }

    @PrePersist void onCreate() { if (createdAt == null) createdAt = Instant.now(); }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getResumeId() { return resumeId; }
    public int getOverallScore() { return overallScore; }
    public int getImpactScore() { return impactScore; }
    public int getClarityScore() { return clarityScore; }
    public int getKeywordsScore() { return keywordsScore; }
    public int getFormattingAtsScore() { return formattingAtsScore; }
    public int getStructureScore() { return structureScore; }
    public String getStrengthsJson() { return strengthsJson; }
    public String getWeaknessesJson() { return weaknessesJson; }
    public String getSuggestionsJson() { return suggestionsJson; }
    public String getMissingKeywordsJson() { return missingKeywordsJson; }
    public String getReportJson() { return reportJson; }
    public String getTargetRole() { return targetRole; }
    public String getPromptVersion() { return promptVersion; }
    public String getModel() { return model; }
    public int getInputTokens() { return inputTokens; }
    public int getOutputTokens() { return outputTokens; }
    public long getLatencyMs() { return latencyMs; }
    public boolean isCached() { return cached; }
    public Instant getCreatedAt() { return createdAt; }
}
