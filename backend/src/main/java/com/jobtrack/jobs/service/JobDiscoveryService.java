package com.jobtrack.jobs.service;

import com.jobtrack.application.dto.ApplicationResponse;
import com.jobtrack.application.dto.PageResponse;
import com.jobtrack.application.service.ApplicationAccess;
import com.jobtrack.exception.BadRequestException;
import com.jobtrack.exception.ConflictException;
import com.jobtrack.exception.NotFoundException;
import com.jobtrack.jobs.dto.DiscoveredJobResponse;
import com.jobtrack.jobs.dto.JobSourceResponse;
import com.jobtrack.jobs.dto.SavedSearchFrequency;
import com.jobtrack.jobs.dto.SavedSearchRequest;
import com.jobtrack.jobs.dto.SavedSearchResponse;
import com.jobtrack.jobs.source.DiscoveredJobDraft;
import com.jobtrack.jobs.source.JobSource;
import com.jobtrack.jobs.source.JobText;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobDiscoveryService {
    private static final int MAX_PAGE_SIZE = 50;
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final ApplicationAccess applications;
    private final List<JobSource> sources;
    private final boolean discoveryEnabled;

    public JobDiscoveryService(JdbcTemplate jdbc, NamedParameterJdbcTemplate named, ApplicationAccess applications,
                               List<JobSource> sources,
                               @Value("${app.job-discovery.enabled:false}") boolean discoveryEnabled) {
        this.jdbc = jdbc;
        this.named = named;
        this.applications = applications;
        this.sources = sources;
        this.discoveryEnabled = discoveryEnabled;
    }

    @Transactional(readOnly = true)
    public PageResponse<DiscoveredJobResponse> search(Long userId, String query, String location, Boolean remote,
                                                       Integer minSalary, int page, int size) {
        if (page < 0) throw new BadRequestException("page must be 0 or greater", "page");
        if (size < 1 || size > MAX_PAGE_SIZE) throw new BadRequestException("size must be between 1 and 50", "size");
        if (minSalary != null && minSalary < 0) throw new BadRequestException("minSalary must be 0 or greater", "minSalary");
        StringBuilder where = new StringBuilder(" WHERE j.active = TRUE ");
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("userId", userId);
        if (query != null && !query.isBlank()) {
            where.append(" AND LOWER(CONCAT_WS(' ', j.title, j.company, j.description)) LIKE :query ESCAPE '!' ");
            params.addValue("query", "%" + escapeLike(query.trim().toLowerCase(Locale.ROOT)) + "%");
        }
        if (location != null && !location.isBlank()) {
            where.append(" AND LOWER(COALESCE(j.location, '')) LIKE :location ESCAPE '!' ");
            params.addValue("location", "%" + escapeLike(location.trim().toLowerCase(Locale.ROOT)) + "%");
        }
        if (remote != null) { where.append(" AND j.remote = :remote "); params.addValue("remote", remote); }
        if (minSalary != null) {
            where.append(" AND COALESCE(j.salary_max, j.salary_min, 0) >= :minSalary ");
            params.addValue("minSalary", minSalary);
        }
        where.append(" AND NOT EXISTS (SELECT 1 FROM dismissed_jobs d WHERE d.user_id=:userId AND d.job_id=j.id) ")
                .append(" AND NOT EXISTS (SELECT 1 FROM tracked_discovered_jobs t WHERE t.user_id=:userId AND t.job_id=j.id) ");
        Long total = named.queryForObject("SELECT COUNT(*) FROM discovered_jobs j" + where, params, Long.class);
        params.addValue("limit", size).addValue("offset", (long) page * size);
        List<DiscoveredJobResponse> content = named.query("SELECT j.id,j.source,j.title,j.company,j.location,j.remote,j.work_arrangement,"
                + "j.salary_min,j.salary_max,j.description,j.url,j.posted_at,j.fetched_at FROM discovered_jobs j" + where
                + " ORDER BY j.posted_at DESC, j.id DESC LIMIT :limit OFFSET :offset", params, JOB_ROW);
        long count = total == null ? 0 : total;
        return new PageResponse<>(content, page, size, count, (int) ((count + size - 1) / size));
    }

    public List<JobSourceResponse> sourceStatus() {
        return sources.stream().map(source -> new JobSourceResponse(source.key(), source.displayName(),
                discoveryEnabled && source.enabled(), source.key().equals("ADZUNA") || source.key().equals("JSEARCH"), attributionUrl(source.key()))).toList();
    }

    @Transactional
    public ApplicationResponse track(Long userId, long jobId) {
        if (isTracked(userId, jobId)) throw new ConflictException("This job is already in your application tracker");
        DiscoveredJobResponse job = findActive(jobId);
        ApplicationResponse application = applications.createDiscoveredApplication(userId, job.company(), job.title(),
                job.url(), job.location(), job.salaryMin(), job.salaryMax());
        jdbc.update("INSERT INTO tracked_discovered_jobs(user_id,job_id,application_id,created_at) VALUES(?,?,?,?)",
                userId, jobId, application.id(), Timestamp.from(Instant.now()));
        jdbc.update("DELETE FROM dismissed_jobs WHERE user_id=? AND job_id=?", userId, jobId);
        return application;
    }

    @Transactional
    public ApplicationResponse trackExternal(Long userId, DiscoveredJobDraft job) {
        if (job.externalId() == null || job.externalId().isBlank() || job.url() == null
                || !(job.url().startsWith("https://") || job.url().startsWith("http://"))) {
            throw new BadRequestException("The job listing is missing a valid application link", "job_id");
        }
        ingest("JSEARCH", List.of(job));
        Long jobId;
        try {
            jobId = jdbc.queryForObject("SELECT id FROM discovered_jobs WHERE source='JSEARCH' AND external_id=? AND active=TRUE",
                    Long.class, bounded(job.externalId(), 255));
        } catch (EmptyResultDataAccessException ex) {
            throw new NotFoundException("Job listing could not be saved");
        }
        return track(userId, jobId);
    }

    @Transactional
    public void dismiss(Long userId, long jobId) {
        findActive(jobId);
        if (isTracked(userId, jobId)) throw new ConflictException("A tracked job cannot be dismissed");
        jdbc.update("INSERT IGNORE INTO dismissed_jobs(user_id,job_id,created_at) VALUES(?,?,?)",
                userId, jobId, Timestamp.from(Instant.now()));
    }

    @Transactional(readOnly = true)
    public List<SavedSearchResponse> savedSearches(long userId) {
        return jdbc.query("SELECT id,name,keywords,location,remote,min_salary,frequency,created_at,updated_at "
                + "FROM saved_searches WHERE user_id=? ORDER BY updated_at DESC,id DESC", SAVED_ROW, userId);
    }

    @Transactional
    public SavedSearchResponse createSavedSearch(long userId, SavedSearchRequest request) {
        Instant now = Instant.now();
        var keyHolder = new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO saved_searches(user_id,name,keywords,location,remote,min_salary,frequency,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, userId); statement.setString(2, request.name().trim());
            statement.setString(3, blankToNull(request.keywords())); statement.setString(4, blankToNull(request.location()));
            if (request.remote() == null) statement.setNull(5, java.sql.Types.BOOLEAN); else statement.setBoolean(5, request.remote());
            if (request.minSalary() == null) statement.setNull(6, java.sql.Types.INTEGER); else statement.setInt(6, request.minSalary());
            statement.setString(7, request.frequency().name()); statement.setTimestamp(8, Timestamp.from(now)); statement.setTimestamp(9, Timestamp.from(now));
            return statement;
        }, keyHolder);
        return findSaved(userId, keyHolder.getKey().longValue());
    }

    @Transactional
    public SavedSearchResponse updateSavedSearch(long userId, long id, SavedSearchRequest request) {
        int updated = jdbc.update("UPDATE saved_searches SET name=?,keywords=?,location=?,remote=?,min_salary=?,frequency=?,updated_at=? WHERE user_id=? AND id=?",
                request.name().trim(), blankToNull(request.keywords()), blankToNull(request.location()), request.remote(),
                request.minSalary(), request.frequency().name(), Timestamp.from(Instant.now()), userId, id);
        if (updated == 0) throw new NotFoundException("Saved search not found");
        return findSaved(userId, id);
    }

    @Transactional
    public void deleteSavedSearch(long userId, long id) {
        if (jdbc.update("DELETE FROM saved_searches WHERE user_id=? AND id=?", userId, id) == 0)
            throw new NotFoundException("Saved search not found");
    }

    /** Claim a source lease in a short transaction; network I/O is always outside that transaction. */
    @Transactional
    public boolean acquireSourceLease(String sourceKey) {
        Instant now = Instant.now();
        jdbc.update("INSERT IGNORE INTO job_source_locks(source_key,lease_until) VALUES(?,?)",
                sourceKey, Timestamp.from(Instant.EPOCH));
        return jdbc.update("UPDATE job_source_locks SET lease_until=? WHERE source_key=? AND lease_until < ?",
                Timestamp.from(now.plus(30, ChronoUnit.MINUTES)), sourceKey, Timestamp.from(now)) == 1;
    }

    @Transactional
    public int ingest(String sourceKey, List<DiscoveredJobDraft> jobs) {
        int count = 0;
        Instant now = Instant.now();
        for (DiscoveredJobDraft job : jobs) {
            String title = JobText.plainText(job.title(), 150);
            String company = JobText.plainText(job.company(), 150);
            String location = blankToNull(JobText.plainText(job.location(), 150));
            String description = JobText.plainText(job.description(), 8_000);
            String url = job.url();
            if (job.externalId() == null || job.externalId().isBlank() || title.isBlank() || company.isBlank()
                    || url == null || url.length() > 500
                    || !(url.startsWith("https://") || url.startsWith("http://"))) continue;
            Integer min = nonNegative(job.salaryMin());
            Integer max = nonNegative(job.salaryMax());
            if (min != null && max != null && min > max) { min = null; max = null; }
            String hash = JobText.dedupeHash(title, company, location);
            String arrangement = normalizeArrangement(job.workArrangement(), job.remote());
            jdbc.update("INSERT INTO discovered_jobs(source,external_id,dedupe_hash,title,company,location,remote,work_arrangement,salary_min,salary_max,description,url,posted_at,fetched_at,active) "
                            + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,TRUE) ON DUPLICATE KEY UPDATE source=VALUES(source),external_id=VALUES(external_id),dedupe_hash=VALUES(dedupe_hash),title=VALUES(title),company=VALUES(company),location=VALUES(location),remote=VALUES(remote),work_arrangement=VALUES(work_arrangement),salary_min=VALUES(salary_min),salary_max=VALUES(salary_max),description=VALUES(description),url=VALUES(url),posted_at=VALUES(posted_at),fetched_at=VALUES(fetched_at),active=TRUE",
                    sourceKey, bounded(job.externalId(), 255), hash, title, company, location, arrangement.equals("REMOTE"), arrangement, min, max,
                    description, bounded(url, 1000), job.postedAt() == null ? null : Timestamp.from(job.postedAt()), Timestamp.from(now));
            count++;
        }
        return count;
    }

    @Transactional
    public int expireStaleJobs() {
        return jdbc.update("UPDATE discovered_jobs SET active=FALSE WHERE active=TRUE AND fetched_at < ?",
                Timestamp.from(Instant.now().minus(90, ChronoUnit.DAYS)));
    }

    @Transactional
    public void releaseSourceLease(String sourceKey, boolean success) {
        jdbc.update("UPDATE job_source_locks SET lease_until=?,last_success_at=CASE WHEN ? THEN ? ELSE last_success_at END WHERE source_key=?",
                Timestamp.from(Instant.EPOCH), success, Timestamp.from(Instant.now()), sourceKey);
    }

    private SavedSearchResponse findSaved(long userId, long id) {
        try {
            return jdbc.queryForObject("SELECT id,name,keywords,location,remote,min_salary,frequency,created_at,updated_at "
                    + "FROM saved_searches WHERE user_id=? AND id=?", SAVED_ROW, userId, id);
        } catch (EmptyResultDataAccessException ex) { throw new NotFoundException("Saved search not found"); }
    }

    private DiscoveredJobResponse findActive(long id) {
        try { return jdbc.queryForObject("SELECT id,source,title,company,location,remote,work_arrangement,salary_min,salary_max,description,url,posted_at,fetched_at FROM discovered_jobs WHERE id=? AND active=TRUE", JOB_ROW, id); }
        catch (EmptyResultDataAccessException ex) { throw new NotFoundException("Job not found"); }
    }

    private boolean isTracked(long userId, long jobId) {
        Integer found = jdbc.queryForObject("SELECT COUNT(*) FROM tracked_discovered_jobs WHERE user_id=? AND job_id=?", Integer.class, userId, jobId);
        return found != null && found > 0;
    }

    private static final RowMapper<DiscoveredJobResponse> JOB_ROW = (rs, row) -> new DiscoveredJobResponse(
            rs.getLong("id"), rs.getString("source"), sourceName(rs.getString("source")), rs.getString("title"),
            rs.getString("company"), rs.getString("location"), rs.getBoolean("remote"),
            nullableInt(rs, "salary_min"), nullableInt(rs, "salary_max"), rs.getString("description"),
            rs.getString("url"), instant(rs.getTimestamp("posted_at")), rs.getString("work_arrangement"),
            instant(rs.getTimestamp("fetched_at")));

    private static final RowMapper<SavedSearchResponse> SAVED_ROW = (rs, row) -> new SavedSearchResponse(
            rs.getLong("id"), rs.getString("name"), rs.getString("keywords"), rs.getString("location"),
            (Boolean) rs.getObject("remote"), nullableInt(rs, "min_salary"),
            SavedSearchFrequency.valueOf(rs.getString("frequency")), instant(rs.getTimestamp("created_at")),
            instant(rs.getTimestamp("updated_at")));

    private static Integer nullableInt(ResultSet rs, String name) throws SQLException {
        int value = rs.getInt(name); return rs.wasNull() ? null : value;
    }
    private static Instant instant(Timestamp timestamp) { return timestamp == null ? null : timestamp.toInstant(); }
    private static String sourceName(String source) {
        return switch (source) { case "ADZUNA" -> "Adzuna"; case "JSEARCH" -> "JSearch"; default -> "Arbeitnow"; };
    }
    private static String attributionUrl(String key) {
        return switch (key) {
            case "ADZUNA" -> "https://www.adzuna.com/";
            case "JSEARCH" -> "https://www.openwebninja.com/api/jsearch";
            default -> "https://www.arbeitnow.com/";
        };
    }
    private static Integer nonNegative(Integer value) { return value == null || value < 0 ? null : value; }
    private static String bounded(String value, int max) { return value.length() <= max ? value : value.substring(0, max); }
    private static String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private static String escapeLike(String value) { return value.replace("!", "!!").replace("%", "!%").replace("_", "!_"); }
    private static String normalizeArrangement(String value, boolean remote) {
        if (value == null) return remote ? "REMOTE" : "ONSITE";
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) { case "REMOTE", "ONSITE", "HYBRID" -> normalized; default -> remote ? "REMOTE" : "ONSITE"; };
    }
}
