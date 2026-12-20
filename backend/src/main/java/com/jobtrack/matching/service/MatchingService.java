package com.jobtrack.matching.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.jobtrack.matching.dto.ExperienceLevelPreference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtrack.jobs.dto.DiscoveredJobResponse;
import com.jobtrack.jobs.dto.JSearchJob;
import com.jobtrack.analytics.service.AnalyticsCache;
import com.jobtrack.matching.dto.JobMatchResponse;
import com.jobtrack.matching.dto.MatchBreakdown;
import com.jobtrack.matching.dto.MatchPreferencesRequest;
import com.jobtrack.matching.dto.MatchPreferencesResponse;
import com.jobtrack.matching.dto.RecommendationFrequency;
import com.jobtrack.matching.dto.RemotePreference;
import com.jobtrack.resume.entity.Resume;
import com.jobtrack.resume.repository.ResumeRepository;
import com.jobtrack.resume.service.ParsedResume;
import com.jobtrack.resume.service.ResumeParser;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MatchingService {
    private final JdbcTemplate jdbc;
    private final ResumeRepository resumes;
    private final ResumeParser parser;
    private final MatchScorer scorer;
    private final ObjectMapper mapper;
    private final AnalyticsCache analyticsCache;

    public MatchingService(JdbcTemplate jdbc, ResumeRepository resumes, ResumeParser parser,
                           MatchScorer scorer, ObjectMapper mapper, AnalyticsCache analyticsCache) {
        this.jdbc = jdbc;
        this.resumes = resumes;
        this.parser = parser;
        this.scorer = scorer;
        this.mapper = mapper;
        this.analyticsCache = analyticsCache;
    }

    @Transactional(readOnly = true)
    public MatchPreferencesResponse preferences(long userId) {
        List<MatchPreferencesResponse> result = jdbc.query("SELECT preferred_location,remote_preference,min_salary,preferred_roles,preferred_skills,experience_level,minimum_match_score,recommendation_frequency,updated_at FROM match_preferences WHERE user_id=?",
                (rs, row) -> new MatchPreferencesResponse(rs.getString("preferred_location"),
                        RemotePreference.valueOf(rs.getString("remote_preference")), nullableInt(rs, "min_salary"),
                        readPreferenceList(rs.getString("preferred_roles")), readPreferenceList(rs.getString("preferred_skills")),
                        ExperienceLevelPreference.valueOf(rs.getString("experience_level")), rs.getInt("minimum_match_score"),
                        RecommendationFrequency.valueOf(rs.getString("recommendation_frequency")),
                        rs.getTimestamp("updated_at").toInstant()), userId);
        return result.isEmpty() ? new MatchPreferencesResponse(null, RemotePreference.ANY, null,
                List.of(), List.of(), ExperienceLevelPreference.ANY, 75, RecommendationFrequency.NEVER, null) : result.getFirst();
    }

    @Transactional
    public MatchPreferencesResponse updatePreferences(long userId, MatchPreferencesRequest request) {
        MatchPreferencesResponse current = preferences(userId);
        Instant now = Instant.now();
        String location = request.preferredLocation() == null || request.preferredLocation().isBlank()
                ? null : request.preferredLocation().trim();
        List<String> roles = request.preferredRoles() == null ? current.preferredRoles()
                : PreferenceValueNormalizer.normalize(request.preferredRoles());
        List<String> skills = request.preferredSkills() == null ? current.preferredSkills()
                : PreferenceValueNormalizer.normalize(request.preferredSkills());
        ExperienceLevelPreference experience = request.experienceLevel() == null ? current.experienceLevel() : request.experienceLevel();
        int minimumScore = request.minimumMatchScore() == null ? current.minimumMatchScore() : request.minimumMatchScore();
        RecommendationFrequency frequency = request.recommendationFrequency() == null
                ? current.recommendationFrequency() : request.recommendationFrequency();
        jdbc.update("INSERT INTO match_preferences(user_id,preferred_location,remote_preference,min_salary,preferred_roles,preferred_skills,experience_level,minimum_match_score,recommendation_frequency,updated_at) VALUES(?,?,?,?,CAST(? AS JSON),CAST(? AS JSON),?,?,?,?) "
                        + "ON DUPLICATE KEY UPDATE preferred_location=VALUES(preferred_location),remote_preference=VALUES(remote_preference),min_salary=VALUES(min_salary),preferred_roles=VALUES(preferred_roles),preferred_skills=VALUES(preferred_skills),experience_level=VALUES(experience_level),minimum_match_score=VALUES(minimum_match_score),recommendation_frequency=VALUES(recommendation_frequency),updated_at=VALUES(updated_at)",
                userId, location, request.remotePreference().name(), request.minSalary(), writePreferenceList(roles), writePreferenceList(skills),
                experience.name(), minimumScore, frequency.name(), Timestamp.from(now));
        refreshUser(userId);
        return new MatchPreferencesResponse(location, request.remotePreference(), request.minSalary(), roles, skills,
                experience, minimumScore, frequency, now);
    }

    @Transactional
    public List<JobMatchResponse> listMatches(long userId) {
        refreshUser(userId);
        return jdbc.query("SELECT m.id,m.job_id,m.score,m.skill_score,m.seniority_score,m.location_score,m.salary_score,"
                        + "m.matched_skills,m.missing_skills,m.breakdown_json,m.explanation,m.computed_at,"
                        + "j.source,j.title,j.company,j.location,j.remote,j.work_arrangement,j.salary_min,j.salary_max,j.description,j.url,j.posted_at,j.fetched_at "
                        + "FROM job_matches m JOIN discovered_jobs j ON j.id=m.job_id "
                        + "WHERE m.user_id=? AND j.active=TRUE ORDER BY m.score DESC,m.job_id ASC LIMIT 500",
                matchRow, userId);
    }

    @Transactional(readOnly = true)
    public List<JSearchJob> scoreLiveJobs(long userId, List<JSearchJob> jobs) {
        Resume resume = resumes.findFirstByUserIdAndIsPrimaryTrue(userId).orElse(null);
        if (resume == null || jobs.isEmpty()) return jobs;
        ParsedResume parsed = parser.parseStoredText(resume.getParsedText());
        Set<String> resumeSkills = Set.copyOf(parsed.skills());
        MatchPreferencesResponse prefs = preferences(userId);
        return jobs.stream().map(job -> {
            DiscoveredJobResponse source = new DiscoveredJobResponse(0, "JSEARCH", "JSearch", job.title(), job.company(),
                    job.location(), job.remote(), job.salaryMin(), job.salaryMax(), job.description(), job.applyUrl(), job.postedAt(),
                    job.workArrangement(), null);
            MatchScoring scoring = scorer.score(source, resumeSkills, parsed.estimatedYearsExperience(),
                    parser.extractSkills(job.description() + " " + job.title()), prefs);
            return new JSearchJob(job.externalId(), job.title(), job.company(), job.location(), job.remote(),
                    job.employmentType(), job.salaryMin(), job.salaryMax(), job.salaryCurrency(), job.description(),
                    job.applyUrl(), job.logoUrl(), job.publisher(), job.postedAt(), job.highlights(), scoring.score(), job.workArrangement());
        }).toList();
    }

    @Transactional
    public int refreshAll() {
        List<Long> users = jdbc.query("SELECT DISTINCT user_id FROM resumes WHERE is_primary=TRUE ORDER BY user_id",
                (rs, row) -> rs.getLong(1));
        users.forEach(this::refreshUser);
        return users.size();
    }

    @Transactional
    public void refreshUser(long userId) {
        Resume resume = resumes.findFirstByUserIdAndIsPrimaryTrue(userId).orElse(null);
        if (resume == null) {
            jdbc.update("DELETE FROM job_matches WHERE user_id=?", userId);
            evictAnalyticsAfterCommit(userId);
            return;
        }
        ParsedResume parsed = parser.parseStoredText(resume.getParsedText());
        MatchPreferencesResponse prefs = preferences(userId);
        List<DiscoveredJobResponse> jobs = jdbc.query("SELECT id,source,title,company,location,remote,work_arrangement,salary_min,salary_max,description,url,posted_at,fetched_at FROM discovered_jobs WHERE active=TRUE ORDER BY id LIMIT 5000",
                JOB_ROW);
        Instant now = Instant.now();
        for (DiscoveredJobResponse job : jobs) {
            MatchScoring score = scorer.score(job, Set.copyOf(parsed.skills()), parsed.estimatedYearsExperience(),
                    parser.extractSkills(job.description() + " " + job.title()), prefs);
            jdbc.update("INSERT INTO job_matches(user_id,resume_id,job_id,score,skill_score,seniority_score,location_score,salary_score,matched_skills,missing_skills,breakdown_json,explanation,computed_at) "
                            + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE resume_id=VALUES(resume_id),score=VALUES(score),skill_score=VALUES(skill_score),seniority_score=VALUES(seniority_score),location_score=VALUES(location_score),salary_score=VALUES(salary_score),matched_skills=VALUES(matched_skills),missing_skills=VALUES(missing_skills),breakdown_json=VALUES(breakdown_json),explanation=VALUES(explanation),computed_at=VALUES(computed_at)",
                    userId, resume.getId(), job.id(), score.score(), score.breakdown().skills(), score.breakdown().seniority(),
                    score.breakdown().location(), score.breakdown().salary(), json(score.matchedSkills()), json(score.missingSkills()),
                    json(score.breakdown()), score.explanation(), Timestamp.from(now));
        }
        jdbc.update("DELETE FROM job_matches WHERE user_id=? AND (resume_id<>? OR job_id NOT IN (SELECT id FROM discovered_jobs WHERE active=TRUE))",
                userId, resume.getId());
        evictAnalyticsAfterCommit(userId);
    }

    private void evictAnalyticsAfterCommit(long userId) {
        if (!org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) { analyticsCache.evict(userId); return; }
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
            @Override public void afterCommit() { analyticsCache.evict(userId); }
        });
    }

    private String json(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (java.io.IOException ex) { throw new IllegalStateException("Could not serialize match result", ex); }
    }

    private static Integer nullableInt(ResultSet rs, String key) throws SQLException {
        int value = rs.getInt(key); return rs.wasNull() ? null : value;
    }
    private static Instant instant(Timestamp value) { return value == null ? null : value.toInstant(); }

    private static final RowMapper<DiscoveredJobResponse> JOB_ROW = (rs, row) -> new DiscoveredJobResponse(
            rs.getLong("id"), rs.getString("source"), sourceName(rs.getString("source")),
            rs.getString("title"), rs.getString("company"), rs.getString("location"), rs.getBoolean("remote"),
            nullableInt(rs, "salary_min"), nullableInt(rs, "salary_max"), rs.getString("description"), rs.getString("url"),
            instant(rs.getTimestamp("posted_at")), rs.getString("work_arrangement"), instant(rs.getTimestamp("fetched_at")));

    private final RowMapper<JobMatchResponse> matchRow = (rs, row) -> new JobMatchResponse(
            rs.getLong("id"), rs.getLong("job_id"), rs.getInt("score"),
            read(rs.getString("breakdown_json"), MatchBreakdown.class),
            readList(rs.getString("matched_skills")),
            readList(rs.getString("missing_skills")), rs.getString("explanation"),
            new DiscoveredJobResponse(rs.getLong("job_id"), rs.getString("source"),
                    sourceName(rs.getString("source")), rs.getString("title"),
                    rs.getString("company"), rs.getString("location"), rs.getBoolean("remote"), nullableInt(rs, "salary_min"),
                    nullableInt(rs, "salary_max"), rs.getString("description"), rs.getString("url"),
                    instant(rs.getTimestamp("posted_at")), rs.getString("work_arrangement"), instant(rs.getTimestamp("fetched_at"))), instant(rs.getTimestamp("computed_at")));

    private static String sourceName(String source) {
        return switch (source) { case "ADZUNA" -> "Adzuna"; case "JSEARCH" -> "JSearch"; default -> "Arbeitnow"; };
    }

    private <T> T read(String value, Class<T> type) throws SQLException {
        try { return mapper.readValue(value, type); }
        catch (java.io.IOException ex) { throw new SQLException("Stored match JSON is invalid", ex); }
    }

    private List<String> readList(String value) throws SQLException {
        try { return mapper.readValue(value, new TypeReference<List<String>>() { }); }
        catch (java.io.IOException ex) { throw new SQLException("Stored match skill list is invalid", ex); }
    }

    private String writePreferenceList(List<String> values) {
        try { return mapper.writeValueAsString(values); }
        catch (java.io.IOException ex) { throw new IllegalStateException("Could not serialize matching preferences", ex); }
    }

    private List<String> readPreferenceList(String value) throws SQLException {
        if (value == null || value.isBlank()) return List.of();
        try { return mapper.readValue(value, new TypeReference<List<String>>() { }); }
        catch (java.io.IOException ex) { throw new SQLException("Stored matching preferences are invalid", ex); }
    }
}
