package com.jobtrack.jobs.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jobtrack.application.dto.ApplicationResponse;
import com.jobtrack.application.entity.ApplicationSource;
import com.jobtrack.application.entity.ApplicationStatus;
import com.jobtrack.application.service.ApplicationAccess;
import com.jobtrack.exception.ConflictException;
import com.jobtrack.exception.NotFoundException;
import com.jobtrack.jobs.dto.DiscoveredJobResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

class JobDiscoveryServiceTest {
    private JdbcTemplate jdbc;
    private NamedParameterJdbcTemplate named;
    private ApplicationAccess applications;
    private JobDiscoveryService service;

    @BeforeEach
    void setUp() {
        jdbc = org.mockito.Mockito.mock(JdbcTemplate.class);
        named = org.mockito.Mockito.mock(NamedParameterJdbcTemplate.class);
        applications = org.mockito.Mockito.mock(ApplicationAccess.class);
        service = new JobDiscoveryService(jdbc, named, applications, List.of(), false);
    }

    @Test
    void searchReturnsStablePageAndAppliesUserStateAndFilters() {
        DiscoveredJobResponse job = new DiscoveredJobResponse(12, "ARBEITNOW", "Arbeitnow", "Java Engineer",
                "Acme", "London", true, 90000, 120000, "Build services", "https://jobs.example/12", Instant.now());
        when(named.queryForObject(anyString(), any(org.springframework.jdbc.core.namedparam.SqlParameterSource.class), eq(Long.class)))
                .thenReturn(1L);
        when(named.query(anyString(), any(org.springframework.jdbc.core.namedparam.SqlParameterSource.class),
                org.mockito.ArgumentMatchers.<RowMapper<DiscoveredJobResponse>>any())).thenReturn(List.of(job));

        var page = service.search(42L, "Java!%", "London", true, 80000, 1, 10);

        assertThat(page.content()).containsExactly(job);
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.totalPages()).isEqualTo(1);
        org.mockito.ArgumentCaptor<String> sql = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.ArgumentCaptor<org.springframework.jdbc.core.namedparam.SqlParameterSource> params =
                org.mockito.ArgumentCaptor.forClass(org.springframework.jdbc.core.namedparam.SqlParameterSource.class);
        verify(named).query(sql.capture(), params.capture(), org.mockito.ArgumentMatchers.<RowMapper<DiscoveredJobResponse>>any());
        assertThat(sql.getValue()).contains("NOT EXISTS (SELECT 1 FROM dismissed_jobs", "NOT EXISTS (SELECT 1 FROM tracked_discovered_jobs")
                .contains("ORDER BY j.posted_at DESC, j.id DESC");
        var values = (org.springframework.jdbc.core.namedparam.MapSqlParameterSource) params.getValue();
        assertThat(values.getValue("userId")).isEqualTo(42L);
        assertThat(values.getValue("query")).isEqualTo("%java!!!%%");
        assertThat(values.getValue("location")).isEqualTo("%london%");
        assertThat(values.getValue("remote")).isEqualTo(true);
        assertThat(values.getValue("minSalary")).isEqualTo(80000);
    }

    @Test
    void searchRejectsInvalidPaginationBeforeCallingDatabase() {
        assertThatThrownBy(() -> service.search(1L, null, null, null, null, -1, 10))
                .isInstanceOf(com.jobtrack.exception.BadRequestException.class);
        assertThatThrownBy(() -> service.search(1L, null, null, null, null, 0, 51))
                .isInstanceOf(com.jobtrack.exception.BadRequestException.class);
        org.mockito.Mockito.verifyNoInteractions(named);
    }

    @Test
    void trackCreatesWishlistApplicationAndRecordsPerUserLink() {
        DiscoveredJobResponse job = new DiscoveredJobResponse(12, "ARBEITNOW", "Arbeitnow", "Java Engineer",
                "Acme", "London", true, 90000, 120000, "Build services", "https://jobs.example/12", Instant.now());
        ApplicationResponse application = new ApplicationResponse(99L, "Acme", "Java Engineer", ApplicationStatus.WISHLIST,
                job.url(), job.location(), job.salaryMin(), job.salaryMax(), null, null, null, List.of("discovered"),
                ApplicationSource.DISCOVERED, Instant.now(), Instant.now(), null);
        when(jdbc.queryForObject(contains("SELECT COUNT(*)"), eq(Integer.class), eq(42L), eq(12L))).thenReturn(0);
        when(jdbc.queryForObject(contains("SELECT id,source,title"), any(RowMapper.class), eq(12L))).thenReturn(job);
        when(applications.createDiscoveredApplication(42L, "Acme", "Java Engineer", job.url(), "London", 90000, 120000))
                .thenReturn(application);

        ApplicationResponse result = service.track(42L, 12L);

        assertThat(result.source()).isEqualTo(ApplicationSource.DISCOVERED);
        assertThat(result.status()).isEqualTo(ApplicationStatus.WISHLIST);
        verify(jdbc).update(eq("INSERT INTO tracked_discovered_jobs(user_id,job_id,application_id,created_at) VALUES(?,?,?,?)"),
                eq(42L), eq(12L), eq(99L), any(Timestamp.class));
        verify(jdbc).update(eq("DELETE FROM dismissed_jobs WHERE user_id=? AND job_id=?"), eq(42L), eq(12L));
    }

    @Test
    void trackReturns404ForMissingJobAndConflictForAlreadyTrackedJob() {
        when(jdbc.queryForObject(contains("SELECT COUNT(*)"), eq(Integer.class), eq(7L), eq(404L))).thenReturn(0);
        when(jdbc.queryForObject(contains("SELECT id,source,title"), any(RowMapper.class), eq(404L)))
                .thenThrow(new EmptyResultDataAccessException(1));
        assertThatThrownBy(() -> service.track(7L, 404L)).isInstanceOf(NotFoundException.class);

        when(jdbc.queryForObject(contains("SELECT COUNT(*)"), eq(Integer.class), eq(7L), eq(405L))).thenReturn(1);
        assertThatThrownBy(() -> service.track(7L, 405L)).isInstanceOf(ConflictException.class);
    }
}
