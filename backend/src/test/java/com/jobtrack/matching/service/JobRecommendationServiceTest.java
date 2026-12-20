package com.jobtrack.matching.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobtrack.notification.email.MailQueueService;
import java.sql.ResultSet;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class JobRecommendationServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void queuesEligibleRoleAndSkillRecommendationsOnceThroughMailOutbox() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        MailQueueService queue = mock(MailQueueService.class);
        when(queue.enqueue(eq(17L), eq("JOB_RECOMMENDATION"), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(92L);
        when(jdbc.query(contains("FROM match_preferences"), any(RowMapper.class), eq(17L))).thenAnswer(invocation -> {
            RowMapper<Object> mapper = invocation.getArgument(1);
            ResultSet row = mock(ResultSet.class);
            when(row.getString("preferred_roles")).thenReturn("[\"Java Developer\"]");
            when(row.getString("preferred_skills")).thenReturn("[\"Java\",\"SQL\"]");
            when(row.getString("experience_level")).thenReturn("ANY");
            when(row.getInt("minimum_match_score")).thenReturn(80);
            when(row.getString("recommendation_frequency")).thenReturn("DAILY");
            return java.util.List.of(mapper.mapRow(row, 0));
        });
        when(jdbc.query(contains("FROM job_matches"), any(RowMapper.class), eq(17L), eq(80))).thenAnswer(invocation -> {
            RowMapper<Object> mapper = invocation.getArgument(1);
            ResultSet row = mock(ResultSet.class);
            when(row.getLong("job_id")).thenReturn(203L);
            when(row.getInt("score")).thenReturn(94);
            when(row.getString("matched_skills")).thenReturn("[\"Java\",\"SQL\"]");
            when(row.getString("title")).thenReturn("Java Developer");
            when(row.getString("company")).thenReturn("Acme");
            when(row.getString("location")).thenReturn("Bengaluru");
            when(row.getString("url")).thenReturn("https://jobs.example/203");
            when(row.getString("description")).thenReturn("Build Spring Boot services.");
            return java.util.List.of(mapper.mapRow(row, 0));
        });
        JobRecommendationService service = new JobRecommendationService(jdbc, new ObjectMapper(), queue, "https://app.example");

        service.dispatchForUser(17L, LocalDate.of(2026, 12, 20), false);

        verify(queue).enqueue(eq(17L), eq("JOB_RECOMMENDATION"), eq("Your JobTrack job recommendations"),
                org.mockito.ArgumentMatchers.contains("Java Developer — Acme (match 94%)"),
                eq("recommendations:daily:2026-12-20"), eq("View job matches"), eq("https://app.example/matches"));
        verify(jdbc).update(anyString(), eq(17L), eq(203L), eq(92L), eq(94), eq("DAILY"), any(java.sql.Timestamp.class));
    }
}
