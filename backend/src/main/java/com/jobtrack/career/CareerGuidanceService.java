package com.jobtrack.career;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtrack.ai.AnalysisUnavailableException;
import com.jobtrack.ai.InvalidAnalysisException;
import com.jobtrack.ai.LlmClient;
import com.jobtrack.ai.LlmRequest;
import com.jobtrack.ai.LlmResult;
import com.jobtrack.ai.ResumeAnalysisSanitizer;
import com.jobtrack.ai.UserAnalysisQuota;
import com.jobtrack.career.dto.CareerGuidanceReport;
import com.jobtrack.career.dto.CareerGuidanceRequest;
import com.jobtrack.career.dto.CareerGuidanceResponse;
import com.jobtrack.exception.NotFoundException;
import com.jobtrack.resume.entity.Resume;
import com.jobtrack.resume.repository.ResumeRepository;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;

@Service
public class CareerGuidanceService {
    private final JdbcTemplate jdbc;
    private final ResumeRepository resumes;
    private final ResumeAnalysisSanitizer sanitizer;
    private final CareerGuidancePrompt prompt;
    private final LlmClient llm;
    private final UserAnalysisQuota quota;
    private final Validator validator;
    private final ObjectMapper mapper;

    public CareerGuidanceService(JdbcTemplate jdbc, ResumeRepository resumes, ResumeAnalysisSanitizer sanitizer,
                                 CareerGuidancePrompt prompt, LlmClient llm, UserAnalysisQuota quota,
                                 Validator validator, ObjectMapper mapper) {
        this.jdbc = jdbc; this.resumes = resumes; this.sanitizer = sanitizer; this.prompt = prompt;
        this.llm = llm; this.quota = quota; this.validator = validator; this.mapper = mapper;
    }

    public CareerGuidanceResponse generate(long userId, CareerGuidanceRequest input) {
        Resume resume = resumes.findByIdAndUserId(input.resumeId(), userId)
                .orElseThrow(() -> new NotFoundException("Resume not found"));
        String role = sanitizer.jobDescription(input.targetRole()).replaceAll("\\s+", " ").strip();
        String resumeText = sanitizer.resume(resume.getParsedText());
        String jobDescription = sanitizer.jobDescription(input.jobDescription());
        String trackerContext = trackerContext(userId);
        String userPrompt = prompt.userPrompt(resumeText, role, jobDescription, trackerContext);
        String model = safeModel(llm.modelName());
        String requestHash = sha256(CareerGuidancePrompt.VERSION + "\n" + model + "\n" + resume.getSha256()
                + "\n" + role + "\n" + jobDescription + "\n" + trackerContext);
        CareerGuidanceResponse cached = findCached(userId, resume.getId(), requestHash, model);
        if (cached != null) return new CareerGuidanceResponse(cached.id(), cached.resumeId(), cached.targetRole(), cached.report(),
                cached.model(), 0, 0, 0, true, cached.demoMode(), cached.createdAt());

        quota.acquire(userId);
        long started = System.nanoTime();
        LlmResult<CareerGuidanceReport> generated;
        try {
            generated = llm.generateJsonWithUsage(new LlmRequest(prompt.systemPrompt(), userPrompt, model), CareerGuidanceReport.class);
        } catch (RuntimeException ex) {
            throw new AnalysisUnavailableException(ex);
        }
        if (generated == null || generated.value() == null || !validator.validate(generated.value()).isEmpty())
            throw new AnalysisUnavailableException(new InvalidAnalysisException());
        Instant now = Instant.now();
        long latency = Math.max(0, (System.nanoTime() - started) / 1_000_000);
        String reportJson = json(generated.value());
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO career_guidance_reports(user_id,resume_id,request_hash,target_role,model,report_json,input_tokens,output_tokens,latency_ms,created_at) VALUES(?,?,?,?,?,?,?,?,?,?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, userId); statement.setLong(2, resume.getId()); statement.setString(3, requestHash);
            statement.setString(4, role); statement.setString(5, model); statement.setString(6, reportJson);
            statement.setInt(7, Math.max(0, generated.inputTokens())); statement.setInt(8, Math.max(0, generated.outputTokens()));
            statement.setLong(9, latency); statement.setTimestamp(10, java.sql.Timestamp.from(now));
            return statement;
        }, key);
        return new CareerGuidanceResponse(key.getKey().longValue(), resume.getId(), role, generated.value(), model,
                Math.max(0, generated.inputTokens()), Math.max(0, generated.outputTokens()), latency,
                false, isDemoModel(model), now);
    }

    public List<CareerGuidanceResponse> history(long userId, long resumeId) {
        if (resumes.findByIdAndUserId(resumeId, userId).isEmpty()) throw new NotFoundException("Resume not found");
        return jdbc.query("SELECT id,resume_id,target_role,report_json,model,input_tokens,output_tokens,latency_ms,created_at FROM career_guidance_reports WHERE user_id=? AND resume_id=? ORDER BY created_at DESC,id DESC LIMIT 30",
                (rs, row) -> new CareerGuidanceResponse(rs.getLong("id"), rs.getLong("resume_id"), rs.getString("target_role"),
                        readReport(rs.getString("report_json")), rs.getString("model"),
                        rs.getInt("input_tokens"), rs.getInt("output_tokens"), rs.getLong("latency_ms"), false,
                        isDemoModel(rs.getString("model")), rs.getTimestamp("created_at").toInstant()), userId, resumeId);
    }

    private CareerGuidanceResponse findCached(long userId, long resumeId, String requestHash, String model) {
        List<CareerGuidanceResponse> rows = jdbc.query("SELECT id,resume_id,target_role,report_json,model,input_tokens,output_tokens,latency_ms,created_at FROM career_guidance_reports WHERE user_id=? AND resume_id=? AND request_hash=? AND model=? ORDER BY id DESC LIMIT 1",
                (rs, row) -> new CareerGuidanceResponse(rs.getLong("id"), rs.getLong("resume_id"), rs.getString("target_role"),
                        readReport(rs.getString("report_json")), rs.getString("model"),
                        rs.getInt("input_tokens"), rs.getInt("output_tokens"), rs.getLong("latency_ms"), true,
                        isDemoModel(rs.getString("model")), rs.getTimestamp("created_at").toInstant()),
                userId, resumeId, requestHash, model);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private static boolean isDemoModel(String model) {
        return model != null && (model.startsWith("jobtrack-fake") || model.startsWith("jobtrack-local"));
    }

    private String trackerContext(long userId) {
        List<String> counts = jdbc.query("SELECT status,COUNT(*) AS amount FROM job_applications WHERE user_id=? AND archived_at IS NULL GROUP BY status ORDER BY status",
                (rs, row) -> rs.getString("status") + "=" + rs.getInt("amount"), userId);
        List<String> roles = jdbc.query("SELECT j.title FROM job_matches m JOIN discovered_jobs j ON j.id=m.job_id WHERE m.user_id=? AND j.active=TRUE ORDER BY m.score DESC,m.job_id LIMIT 5",
                (rs, row) -> rs.getString(1), userId);
        return "Application stages: " + (counts.isEmpty() ? "no tracker activity" : String.join(", ", counts))
                + "\nTop matching role titles: " + (roles.isEmpty() ? "no calculated job matches" : String.join(", ", roles));
    }

    private String json(CareerGuidanceReport report) {
        try { return mapper.writeValueAsString(report); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Career guidance report could not be stored", ex); }
    }

    private CareerGuidanceReport readReport(String json) throws java.sql.SQLException {
        try { return mapper.readValue(json, CareerGuidanceReport.class); }
        catch (JsonProcessingException ex) { throw new java.sql.SQLException("Stored career guidance JSON is invalid", ex); }
    }

    private static String safeModel(String value) {
        String model = value == null ? "unknown" : value.replaceAll("[^A-Za-z0-9._-]", "");
        return model.isBlank() ? "unknown" : model.substring(0, Math.min(model.length(), 80));
    }

    private static String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 unavailable", ex); }
    }
}
