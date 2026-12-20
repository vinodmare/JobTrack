package com.jobtrack.jobs.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.jobtrack.jobs.dto.JSearchJob;
import com.jobtrack.jobs.dto.JSearchPageResponse;
import com.jobtrack.jobs.source.DiscoveredJobDraft;
import com.jobtrack.jobs.source.JobText;
import com.jobtrack.matching.service.MatchingService;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class JSearchService {
    private static final Logger log = LoggerFactory.getLogger(JSearchService.class);
    private static final int MAX_PAGE = 10;
    private final WebClient client;
    private final JSearchRequestQuota quota;
    private final MatchingService matching;
    private final Clock clock;
    private final String apiKey;
    private final String apiHost;
    private final String apiRoot;
    private final String defaultCountry;
    private final TtlCache<SearchKey, JSearchPageResponse> searches;
    private final TtlCache<String, JSearchJob> details;

    public JSearchService(WebClient jobSourceWebClient, JSearchRequestQuota quota,
                          MatchingService matching, Clock analysisClock,
                          @Value("${app.jsearch.rapidapi-key:}") String apiKey,
                          @Value("${app.jsearch.rapidapi-host:jsearch.p.rapidapi.com}") String apiHost,
                          @Value("${app.jsearch.country:in}") String defaultCountry) {
        this.client = jobSourceWebClient;
        this.quota = quota;
        this.matching = matching;
        this.clock = analysisClock;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        String configuredHost = apiHost == null ? "" : apiHost.trim().toLowerCase(Locale.ROOT);
        this.apiHost = configuredHost.matches("[a-z0-9.-]{3,255}") ? configuredHost : "jsearch.p.rapidapi.com";
        this.apiRoot = "https://" + this.apiHost;
        this.defaultCountry = normalizeCountry(defaultCountry);
        this.searches = new TtlCache<>(clock, Duration.ofMinutes(15), 256);
        this.details = new TtlCache<>(clock, Duration.ofMinutes(15), 512);
    }

    public JSearchPageResponse search(long userId, String query, String location, String workArrangement,
                                      String employmentType, String datePosted, Integer minSalary,
                                      Integer maxSalary, String company, String experienceLevel,
                                      String country, String cursor, int page) {
        quota.acquire(userId, "search");
        if (apiKey.isBlank()) throw new JobSearchUnavailableException("Live job search is not configured. Add RAPIDAPI_KEY to .env and restart the backend.", HttpStatus.SERVICE_UNAVAILABLE);
        String q = JobText.plainText(query, 120).trim();
        if (q.isBlank()) throw new com.jobtrack.exception.BadRequestException("query is required", "query");
        String loc = location == null ? "" : JobText.plainText(location, 120).trim();
        String employer = company == null ? "" : JobText.plainText(company, 120).trim();
        String countryCode = normalizeCountry(country == null || country.isBlank() ? defaultCountry : country);
        if (page < 1 || page > MAX_PAGE) throw new com.jobtrack.exception.BadRequestException("page must be between 1 and " + MAX_PAGE, "page");
        if (minSalary != null && minSalary < 0) throw new com.jobtrack.exception.BadRequestException("minSalary must be 0 or greater", "minSalary");

        SearchKey key = new SearchKey(q.toLowerCase(Locale.ROOT), loc.toLowerCase(Locale.ROOT), workArrangement,
                normalizeFilter(employmentType), normalizeFilter(datePosted), minSalary, maxSalary,
                employer.toLowerCase(Locale.ROOT), normalizeFilter(experienceLevel), countryCode,
                cursor == null ? "" : cursor.strip(), page);
        JSearchPageResponse cached = searches.get(key);
        if (cached != null) return scoreForUser(userId, cached);

        JsonNode response = requestSearch(key);
        JsonNode rows = rows(response);
        List<JSearchJob> jobs = new ArrayList<>();
        if (rows != null && rows.isArray()) {
            for (JsonNode row : rows) {
                JSearchJob job = fromRow(row);
                if (job.externalId() == null || job.externalId().isBlank() || job.title().isBlank() || job.company().isBlank() || job.applyUrl() == null) continue;
                if (key.workArrangement() != null && !key.workArrangement().equals(job.workArrangement())) continue;
                if (!key.company().isBlank() && !job.company().toLowerCase(Locale.ROOT).contains(key.company())) continue;
                if (minSalary != null && job.salaryMax() != null && job.salaryMax() < minSalary) continue;
                if (maxSalary != null && job.salaryMin() != null && job.salaryMin() > maxSalary) continue;
                jobs.add(job);
                details.put(detailKey(job.externalId(), countryCode), job);
            }
        }
        String nextCursor = nextCursor(response);
        JSearchPageResponse result = new JSearchPageResponse(List.copyOf(jobs), page,
                nextCursor != null && !nextCursor.isBlank(), nextCursor, clock.instant());
        searches.put(key, result);
        return scoreForUser(userId, result);
    }

    public boolean isConfigured() { return !apiKey.isBlank(); }

    public List<DiscoveredJobDraft> fetchForDiscovery(String query, String location, String country) {
        if (apiKey.isBlank()) return List.of();
        String q = JobText.plainText(query, 120).trim();
        if (q.isBlank()) return List.of();
        String loc = location == null ? "" : JobText.plainText(location, 120).trim();
        String countryCode = normalizeCountry(country == null || country.isBlank() ? defaultCountry : country);
        SearchKey key = new SearchKey(q.toLowerCase(Locale.ROOT), loc.toLowerCase(Locale.ROOT), null,
                null, null, null, null, "", null, countryCode, "", 1);
        JsonNode response = requestSearch(key);
        JsonNode rows = rows(response);
        if (rows == null || !rows.isArray()) return List.of();
        List<DiscoveredJobDraft> jobs = new ArrayList<>();
        for (JsonNode row : rows) {
            JSearchJob job = fromRow(row);
            if (job.externalId() == null || job.externalId().isBlank() || job.title().isBlank()
                    || job.company().isBlank() || job.applyUrl() == null) continue;
            jobs.add(new DiscoveredJobDraft(job.externalId(), job.title(), job.company(), job.location(),
                    job.remote(), job.salaryMin(), job.salaryMax(), job.description(), job.applyUrl(), job.postedAt(),
                    job.workArrangement()));
        }
        return List.copyOf(jobs);
    }

    public JSearchJob jobDetails(long userId, String externalId, String country) {
        quota.acquire(userId, "details");
        if (apiKey.isBlank()) throw new JobSearchUnavailableException("Live job search is not configured. Add RAPIDAPI_KEY to .env and restart the backend.", HttpStatus.SERVICE_UNAVAILABLE);
        String id = validateExternalId(externalId);
        String countryCode = normalizeCountry(country == null || country.isBlank() ? defaultCountry : country);
        String key = detailKey(id, countryCode);
        JSearchJob cached = details.get(key);
        if (cached != null) return scoreForUser(userId, cached);
        URI uri = UriComponentsBuilder.fromHttpUrl(apiRoot + "/job-details")
                .queryParam("job_id", id).queryParam("country", countryCode).build().encode().toUri();
        JsonNode response = request(uri);
        JsonNode row = firstRow(response);
        if (row == null || row.isMissingNode() || row.isNull()) throw new com.jobtrack.exception.NotFoundException("Job listing not found at the source");
        JSearchJob result = fromRow(row);
        details.put(key, result);
        return scoreForUser(userId, result);
    }

    /** Fetch the listing for the discovery service to add to the application tracker. */
    public DiscoveredJobDraft prepareTracking(long userId, String externalId, String country) {
        quota.acquire(userId, "track");
        JSearchJob job = jobDetails(userId, externalId, country);
        return new DiscoveredJobDraft(job.externalId(), job.title(), job.company(),
                job.location(), job.remote(), job.salaryMin(), job.salaryMax(), job.description(), job.applyUrl(), job.postedAt(),
                job.workArrangement());
    }

    private JsonNode requestSearch(SearchKey key) {
        String query = key.query() + (key.company().isBlank() ? "" : " at " + key.company())
                + (key.location().isBlank() ? "" : " in " + key.location());
        UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(apiRoot + "/search-v2")
                .queryParam("query", query)
                .queryParam("country", key.country());
        if (!key.location().isBlank()) builder.queryParam("location", key.location());
        if (!key.cursor().isBlank()) builder.queryParam("cursor", key.cursor());
        if ("REMOTE".equals(key.workArrangement())) builder.queryParam("work_from_home", true);
        if (key.employmentType() != null) builder.queryParam("employment_types", key.employmentType());
        if (key.datePosted() != null) builder.queryParam("date_posted", key.datePosted().toLowerCase(Locale.ROOT));
        if (key.experienceLevel() != null) {
            String requirement = switch (key.experienceLevel()) {
                case "NO_EXPERIENCE" -> "no_experience";
                case "UNDER_3_YEARS" -> "under_3_years_experience";
                case "OVER_3_YEARS" -> "more_than_3_years_experience";
                default -> null;
            };
            if (requirement != null) builder.queryParam("job_requirements", requirement);
        }
        return request(builder.build().encode().toUri());
    }

    private JsonNode request(URI uri) {
        quota.acquireProviderRequest();
        try {
            return client.get().uri(uri).header("X-RapidAPI-Key", apiKey).header("X-RapidAPI-Host", apiHost)
                    .retrieve().bodyToMono(JsonNode.class).block(Duration.ofSeconds(10));
        } catch (WebClientResponseException ex) {
            log.warn("JSearch upstream request returned HTTP {}", ex.getStatusCode().value());
            if (ex.getStatusCode().value() == 429)
                throw new JobSearchUnavailableException("JSearch request quota is temporarily exhausted. Wait a minute and try again.", HttpStatus.TOO_MANY_REQUESTS);
            throw new JobSearchUnavailableException("Live job search is temporarily unavailable. Please try again shortly.", HttpStatus.BAD_GATEWAY);
        } catch (RuntimeException ex) {
            if (ex instanceof JobSearchUnavailableException unavailable) throw unavailable;
            log.warn("JSearch upstream request failed: {}", ex.getClass().getSimpleName());
            throw new JobSearchUnavailableException("Live job search is temporarily unavailable. Please try again shortly.", HttpStatus.BAD_GATEWAY);
        }
    }

    private JSearchJob fromRow(JsonNode row) {
        String id = text(row, "job_id");
        String title = JobText.plainText(text(row, "job_title"), 150);
        String company = JobText.plainText(text(row, "employer_name"), 150);
        String city = text(row, "job_city");
        String state = text(row, "job_state");
        String country = text(row, "job_country");
        String location = String.join(", ", List.of(city, state, country).stream().filter(value -> !value.isBlank()).distinct().toList());
        String applyUrl = safeHttpUrl(text(row, "job_apply_link"));
        if (applyUrl == null) applyUrl = safeHttpUrl(text(row, "job_google_link"));
        Integer min = salary(row.path("job_min_salary"));
        Integer max = salary(row.path("job_max_salary"));
        if (min != null && max != null && min > max) { min = null; max = null; }
        String arrangement = JobWorkArrangement.from(row);
        return new JSearchJob(id, title, company, location.isBlank() ? null : location,
                arrangement.equals("REMOTE"), text(row, "job_employment_type"), min, max,
                text(row, "job_salary_currency"), JobText.plainText(text(row, "job_description"), 8_000),
                applyUrl, safeHttpUrl(text(row, "employer_logo")), text(row, "job_publisher"),
                parseInstant(text(row, "job_posted_at_datetime_utc"), row.path("job_posted_at_timestamp").asLong(0)),
                highlights(row.path("job_highlights")), null, arrangement);
    }

    private static List<String> highlights(JsonNode highlights) {
        if (highlights == null || !highlights.isObject()) return List.of();
        List<String> result = new ArrayList<>();
        highlights.fields().forEachRemaining(entry -> {
            JsonNode values = entry.getValue();
            if (values != null && values.isArray()) for (JsonNode value : values) {
                String text = JobText.plainText(value.asText(""), 300);
                if (!text.isBlank() && result.size() < 8) result.add(text);
            }
        });
        return List.copyOf(result);
    }

    private static Integer salary(JsonNode value) {
        if (value == null || value.isNull() || !value.isNumber()) return null;
        double amount = value.asDouble(-1);
        return amount < 0 || amount > 2_000_000_000d ? null : (int) Math.round(amount);
    }

    private static Instant parseInstant(String value, long epochSeconds) {
        if (value != null && !value.isBlank()) {
            try { return Instant.parse(value); } catch (RuntimeException ignored) { /* Use provider epoch field. */ }
        }
        return epochSeconds > 0 ? Instant.ofEpochSecond(epochSeconds) : null;
    }

    private static String text(JsonNode row, String name) {
        JsonNode value = row == null ? null : row.get(name);
        return value == null || value.isNull() ? "" : value.asText("");
    }

    private static JsonNode rows(JsonNode response) {
        if (response == null) return null;
        JsonNode data = response.path("data");
        if (data.isArray()) return data;
        if (data.path("jobs").isArray()) return data.path("jobs");
        if (response.path("jobs").isArray()) return response.path("jobs");
        return null;
    }

    private static JsonNode firstRow(JsonNode response) {
        JsonNode data = response == null ? null : response.path("data");
        if (data == null || data.isMissingNode() || data.isNull()) return null;
        if (data.isArray()) return data.path(0);
        if (data.path("jobs").isArray()) return data.path("jobs").path(0);
        if (data.has("job_id")) return data;
        return null;
    }

    private static String nextCursor(JsonNode response) {
        JsonNode data = response == null ? null : response.path("data");
        String cursor = data == null ? "" : data.path("cursor").asText("");
        if (cursor.isBlank() && response != null) cursor = response.path("cursor").asText("");
        return cursor.isBlank() ? null : cursor;
    }

    private static String safeHttpUrl(String value) {
        return value != null && (value.startsWith("https://") || value.startsWith("http://")) ? value : null;
    }

    private static String normalizeCountry(String value) {
        String country = value == null ? "in" : value.trim().toLowerCase(Locale.ROOT);
        return country.matches("[a-z]{2}") ? country : "in";
    }

    private static String normalizeFilter(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String validateExternalId(String value) {
        if (value == null || !value.matches("[A-Za-z0-9_-]{1,255}"))
            throw new com.jobtrack.exception.BadRequestException("job_id is invalid", "job_id");
        return value;
    }

    private static String detailKey(String id, String country) { return id + ":" + country; }

    private JSearchPageResponse scoreForUser(long userId, JSearchPageResponse page) {
        return new JSearchPageResponse(matching.scoreLiveJobs(userId, page.jobs()), page.page(), page.hasMore(), page.nextCursor(), page.fetchedAt());
    }

    private JSearchJob scoreForUser(long userId, JSearchJob job) {
        return matching.scoreLiveJobs(userId, List.of(job)).getFirst();
    }

    private record SearchKey(String query, String location, String workArrangement, String employmentType,
                             String datePosted, Integer minSalary, Integer maxSalary, String company,
                             String experienceLevel, String country, String cursor, int page) { }
}
