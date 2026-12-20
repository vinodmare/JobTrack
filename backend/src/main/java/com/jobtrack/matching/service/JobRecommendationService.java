package com.jobtrack.matching.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtrack.matching.dto.ExperienceLevelPreference;
import com.jobtrack.matching.dto.RecommendationFrequency;
import com.jobtrack.matching.dto.RecommendationHistoryResponse;
import com.jobtrack.notification.email.MailQueueService;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.WeekFields;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sends only high scoring, preference-filtered recommendations through the durable mail outbox. */
@Service
public class JobRecommendationService {
    private static final Logger log = LoggerFactory.getLogger(JobRecommendationService.class);
    private static final int MAX_RECOMMENDATIONS = 5;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final MailQueueService mailQueue;
    private final String appUrl;

    public JobRecommendationService(JdbcTemplate jdbc, ObjectMapper mapper, MailQueueService mailQueue,
                                    @Value("${app.notifications.public-base-url:http://localhost:3000}") String appUrl) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.mailQueue = mailQueue;
        this.appUrl = appUrl.replaceAll("/+$", "");
    }

    public void dispatchScheduled(LocalDate today) {
        if (!mailQueue.isEnabled()) return;
        List<Long> users = jdbc.query("SELECT user_id FROM match_preferences WHERE recommendation_frequency IN ('DAILY','WEEKLY') ORDER BY user_id",
                (rs, row) -> rs.getLong(1));
        boolean monday = today.getDayOfWeek() == java.time.DayOfWeek.MONDAY;
        for (long userId : users) {
            try {
                dispatchForUser(userId, today, monday);
            } catch (RuntimeException ex) {
                log.warn("Job recommendation email could not be queued: userId={}, exception={}", userId, ex.getClass().getSimpleName());
            }
        }
    }

    @Transactional
    public void dispatchForUser(long userId, LocalDate today, boolean monday) {
        List<Preference> rows = jdbc.query("SELECT preferred_roles,preferred_skills,experience_level,minimum_match_score,recommendation_frequency FROM match_preferences WHERE user_id=?",
                (rs, row) -> new Preference(readList(rs.getString("preferred_roles")), readList(rs.getString("preferred_skills")),
                        ExperienceLevelPreference.valueOf(rs.getString("experience_level")), rs.getInt("minimum_match_score"),
                        RecommendationFrequency.valueOf(rs.getString("recommendation_frequency"))), userId);
        if (rows.isEmpty()) return;
        Preference pref = rows.getFirst();
        if (pref.frequency() == RecommendationFrequency.NEVER || pref.frequency() == RecommendationFrequency.WEEKLY && !monday) return;

        List<Recommendation> recommendations = jdbc.query("SELECT m.job_id,m.score,m.matched_skills,j.title,j.company,j.location,j.url,j.description "
                        + "FROM job_matches m JOIN discovered_jobs j ON j.id=m.job_id "
                        + "WHERE m.user_id=? AND j.active=TRUE AND m.score>=? "
                        + "AND NOT EXISTS (SELECT 1 FROM job_recommendation_email_history h WHERE h.user_id=m.user_id AND h.job_id=m.job_id) "
                        + "ORDER BY m.score DESC,m.computed_at DESC,m.job_id ASC LIMIT 300",
                (rs, row) -> new Recommendation(rs.getLong("job_id"), rs.getInt("score"), rs.getString("matched_skills"),
                        rs.getString("title"), rs.getString("company"), rs.getString("location"), rs.getString("url"), rs.getString("description")),
                userId, pref.minimumScore());
        List<Recommendation> selected = recommendations.stream().filter(job -> matches(job, pref)).limit(MAX_RECOMMENDATIONS).toList();
        if (selected.isEmpty()) return;

        String digestKey = digestKey(pref.frequency(), today);
        StringBuilder message = new StringBuilder("These jobs meet your saved match score and preference filters:\n\n");
        for (Recommendation recommendation : selected) {
            message.append(recommendation.title()).append(" — ").append(recommendation.company())
                    .append(" (match ").append(recommendation.score()).append("%)");
            if (recommendation.location() != null && !recommendation.location().isBlank()) message.append(" · ").append(recommendation.location());
            message.append('\n');
        }
        message.append("\nOpen JobTrack to review match details and tailor your resume before applying.");
        Long queueId = mailQueue.enqueue(userId, "JOB_RECOMMENDATION",
                "Your JobTrack job recommendations", message.toString(), digestKey,
                "View job matches", appUrl + "/matches");
        if (queueId == null) return;
        Instant queuedAt = Instant.now();
        for (Recommendation recommendation : selected) {
            jdbc.update("INSERT IGNORE INTO job_recommendation_email_history(user_id,job_id,mail_queue_id,match_score,frequency,queued_at) VALUES(?,?,?,?,?,?)",
                    userId, recommendation.jobId(), queueId, recommendation.score(), pref.frequency().name(), Timestamp.from(queuedAt));
        }
    }

    @Transactional(readOnly = true)
    public List<RecommendationHistoryResponse> history(long userId) {
        return jdbc.query("SELECT h.id,h.job_id,j.title,j.company,j.location,j.url,h.match_score,h.frequency,q.status AS delivery_status,h.queued_at "
                        + "FROM job_recommendation_email_history h JOIN discovered_jobs j ON j.id=h.job_id "
                        + "LEFT JOIN mail_queue q ON q.id=h.mail_queue_id WHERE h.user_id=? ORDER BY h.queued_at DESC,h.id DESC LIMIT 100",
                (rs, row) -> new RecommendationHistoryResponse(rs.getLong("id"), rs.getLong("job_id"), rs.getString("title"),
                        rs.getString("company"), rs.getString("location"), rs.getString("url"), rs.getInt("match_score"),
                        rs.getString("frequency"), rs.getString("delivery_status"), rs.getTimestamp("queued_at").toInstant()), userId);
    }

    private boolean matches(Recommendation job, Preference pref) {
        String content = (job.title() + " " + job.description()).toLowerCase(Locale.ROOT);
        if (!pref.roles().isEmpty() && pref.roles().stream().noneMatch(role -> content.contains(role.toLowerCase(Locale.ROOT)))) return false;
        Set<String> matchedSkills = Set.copyOf(readList(job.matchedSkills()).stream().map(value -> value.toLowerCase(Locale.ROOT)).toList());
        if (!pref.skills().isEmpty() && pref.skills().stream().map(value -> value.toLowerCase(Locale.ROOT)).noneMatch(matchedSkills::contains)) return false;
        return matchesExperience(content, pref.experience());
    }

    private static boolean matchesExperience(String content, ExperienceLevelPreference experience) {
        return switch (experience) {
            case ANY -> true;
            case ENTRY_LEVEL -> containsAny(content, "intern", "entry level", "entry-level", "junior", "graduate", "fresher");
            case UNDER_3_YEARS -> containsAny(content, "0-2 years", "0 to 2 years", "1-2 years", "1 to 2 years", "0-3 years", "under 3 years", "junior", "entry-level");
            case OVER_3_YEARS -> containsAny(content, "3+ years", "4+ years", "5+ years", "more than 3 years", "senior", "staff", "principal", "lead")
                    || !containsAny(content, "intern", "entry-level", "fresher", "graduate trainee");
        };
    }

    private List<String> readList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try { return mapper.readValue(json, new TypeReference<List<String>>() { }); }
        catch (java.io.IOException ex) { return List.of(); }
    }

    private static boolean containsAny(String value, String... terms) {
        for (String term : terms) if (value.contains(term)) return true;
        return false;
    }

    private static String digestKey(RecommendationFrequency frequency, LocalDate today) {
        if (frequency == RecommendationFrequency.WEEKLY) {
            WeekFields iso = WeekFields.ISO;
            return "recommendations:weekly:" + today.get(iso.weekBasedYear()) + ":" + today.get(iso.weekOfWeekBasedYear());
        }
        return "recommendations:daily:" + today;
    }

    private record Preference(List<String> roles, List<String> skills, ExperienceLevelPreference experience,
                              int minimumScore, RecommendationFrequency frequency) { }
    private record Recommendation(long jobId, int score, String matchedSkills, String title, String company,
                                  String location, String url, String description) { }
}
