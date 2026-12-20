package com.jobtrack.analytics.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtrack.analytics.dto.AnalyticsResponse;
import com.jobtrack.analytics.dto.FunnelAnalytics;
import com.jobtrack.analytics.dto.SkillGapTrend;
import com.jobtrack.analytics.dto.SourceEffectiveness;
import com.jobtrack.analytics.dto.StageDuration;
import com.jobtrack.analytics.dto.WeeklyVelocity;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final AnalyticsCache cache;

    public AnalyticsService(JdbcTemplate jdbc, ObjectMapper mapper, AnalyticsCache cache) {
        this.jdbc = jdbc; this.mapper = mapper; this.cache = cache;
    }

    @Transactional(readOnly = true)
    public AnalyticsResponse dashboard(long userId) {
        var cached = cache.get(userId);
        if (cached.isPresent()) return cached.get();
        AnalyticsResponse response = new AnalyticsResponse(funnel(userId), timeInStage(userId), sources(userId), velocity(userId), skillGaps(userId), Instant.now());
        cache.put(userId, response);
        return response;
    }

    private FunnelAnalytics funnel(long userId) {
        int[] values = jdbc.queryForObject("SELECT "
                        + "COALESCE(SUM(EXISTS(SELECT 1 FROM application_status_history h WHERE h.application_id=a.id AND h.user_id=a.user_id AND h.to_status IN ('APPLIED','SCREENING','INTERVIEW','OFFER','REJECTED','WITHDRAWN'))),0),"
                        + "COALESCE(SUM(EXISTS(SELECT 1 FROM application_status_history h WHERE h.application_id=a.id AND h.user_id=a.user_id AND h.to_status IN ('SCREENING','INTERVIEW','OFFER'))),0),"
                        + "COALESCE(SUM(EXISTS(SELECT 1 FROM application_status_history h WHERE h.application_id=a.id AND h.user_id=a.user_id AND h.to_status IN ('INTERVIEW','OFFER'))),0),"
                        + "COALESCE(SUM(EXISTS(SELECT 1 FROM application_status_history h WHERE h.application_id=a.id AND h.user_id=a.user_id AND h.to_status='OFFER')),0),"
                        + "COALESCE(SUM(EXISTS(SELECT 1 FROM application_status_history h WHERE h.application_id=a.id AND h.user_id=a.user_id AND h.to_status IN ('SCREENING','INTERVIEW','OFFER','REJECTED'))),0) "
                        + "FROM job_applications a WHERE a.user_id=? AND a.archived_at IS NULL",
                (rs, row) -> new int[]{rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getInt(5)}, userId);
        int applied = values[0];
        int responseRate = applied == 0 ? 0 : Math.round(values[4] * 100f / applied);
        return new FunnelAnalytics(applied, values[1], values[2], values[3], responseRate);
    }

    private List<StageDuration> timeInStage(long userId) {
        List<HistoryEvent> rows = jdbc.query("SELECT h.application_id,h.to_status,h.changed_at FROM application_status_history h "
                        + "JOIN job_applications a ON a.id=h.application_id AND a.user_id=h.user_id "
                        + "WHERE h.user_id=? AND a.archived_at IS NULL ORDER BY h.application_id,h.changed_at,h.id",
                (rs, row) -> new HistoryEvent(rs.getLong(1), rs.getString(2), rs.getTimestamp(3).toInstant()), userId);
        Map<Long, List<HistoryEvent>> applications = new HashMap<>();
        for (HistoryEvent event : rows) applications.computeIfAbsent(event.applicationId(), ignored -> new ArrayList<>()).add(event);
        Map<String, Long> totalDays = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        Instant now = Instant.now();
        for (List<HistoryEvent> history : applications.values()) {
            for (int index = 0; index < history.size(); index++) {
                HistoryEvent current = history.get(index);
                Instant until = index + 1 < history.size() ? history.get(index + 1).changedAt() : now;
                long days = Math.max(0, ChronoUnit.DAYS.between(current.changedAt(), until));
                totalDays.merge(current.status(), days, Long::sum);
                counts.merge(current.status(), 1, Integer::sum);
            }
        }
        return counts.keySet().stream().sorted().map(status -> new StageDuration(status,
                (int) Math.round(totalDays.get(status) / (double) counts.get(status)), counts.get(status))).toList();
    }

    private List<SourceEffectiveness> sources(long userId) {
        return jdbc.query("SELECT a.source,COUNT(*) applications,"
                        + "SUM(EXISTS(SELECT 1 FROM application_status_history h WHERE h.user_id=a.user_id AND h.application_id=a.id AND h.to_status IN ('SCREENING','INTERVIEW','OFFER','REJECTED'))) responses,"
                        + "SUM(EXISTS(SELECT 1 FROM application_status_history h WHERE h.user_id=a.user_id AND h.application_id=a.id AND h.to_status='OFFER')) offers "
                        + "FROM job_applications a WHERE a.user_id=? AND a.archived_at IS NULL GROUP BY a.source ORDER BY a.source",
                (rs, row) -> {
                    int count = rs.getInt("applications"); int responses = rs.getInt("responses");
                    return new SourceEffectiveness(rs.getString("source"), count, responses, rs.getInt("offers"),
                            count == 0 ? 0 : Math.round(responses * 100f / count));
                }, userId);
    }

    private List<WeeklyVelocity> velocity(long userId) {
        LocalDate thisWeek = LocalDate.now(ZoneOffset.UTC).with(WeekFields.ISO.dayOfWeek(), 1);
        LocalDate start = thisWeek.minusWeeks(11);
        Map<LocalDate, Integer> counts = new HashMap<>();
        List<Map.Entry<LocalDate, Integer>> rows = jdbc.query("SELECT DATE_SUB(DATE(created_at), INTERVAL WEEKDAY(created_at) DAY) week_start,COUNT(*) total "
                        + "FROM job_applications WHERE user_id=? AND archived_at IS NULL AND created_at>=? GROUP BY week_start ORDER BY week_start",
                (rs, row) -> Map.entry(rs.getDate("week_start").toLocalDate(), rs.getInt("total")), userId, java.sql.Date.valueOf(start));
        rows.forEach(row -> counts.put(row.getKey(), row.getValue()));
        List<WeeklyVelocity> result = new ArrayList<>();
        for (int offset = 0; offset < 12; offset++) {
            LocalDate week = start.plusWeeks(offset);
            result.add(new WeeklyVelocity(week.toString(), counts.getOrDefault(week, 0)));
        }
        return List.copyOf(result);
    }

    private List<SkillGapTrend> skillGaps(long userId) {
        Map<String, Integer> counts = new HashMap<>();
        List<String> lists = jdbc.query("SELECT m.missing_skills FROM job_matches m JOIN resumes r ON r.id=m.resume_id AND r.user_id=m.user_id "
                        + "JOIN discovered_jobs j ON j.id=m.job_id WHERE m.user_id=? AND r.is_primary=TRUE AND j.active=TRUE",
                (rs, row) -> rs.getString(1), userId);
        for (String skillsJson : lists) {
            try {
                for (String skill : mapper.readValue(skillsJson, new TypeReference<List<String>>() { }))
                    counts.merge(skill, 1, Integer::sum);
            } catch (java.io.IOException ex) { throw new IllegalStateException("Stored match skill list is invalid", ex); }
        }
        return counts.entrySet().stream().map(entry -> new SkillGapTrend(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparingInt(SkillGapTrend::mentions).reversed().thenComparing(SkillGapTrend::skill, String.CASE_INSENSITIVE_ORDER))
                .limit(12).toList();
    }

    private record HistoryEvent(long applicationId, String status, Instant changedAt) { }
}
