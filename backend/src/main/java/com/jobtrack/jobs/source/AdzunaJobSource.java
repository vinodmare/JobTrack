package com.jobtrack.jobs.source;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Component
public class AdzunaJobSource implements JobSource {
    private final WebClient client;
    private final JobSourceExecutor executor;
    private final String appId;
    private final String appKey;
    private final String country;
    private final int pageSize;
    private final boolean sourceEnabled;

    public AdzunaJobSource(WebClient jobSourceWebClient, JobSourceExecutor executor,
                           @Value("${app.job-discovery.sources.adzuna.app-id:}") String appId,
                           @Value("${app.job-discovery.sources.adzuna.app-key:}") String appKey,
                           @Value("${app.job-discovery.sources.adzuna.country:gb}") String country,
                           @Value("${app.job-discovery.page-size:50}") int pageSize,
                           @Value("${app.job-discovery.sources.adzuna.enabled:false}") boolean sourceEnabled) {
        this.client = jobSourceWebClient;
        this.executor = executor;
        this.appId = appId;
        this.appKey = appKey;
        this.country = country.matches("(?i)^[a-z]{2}$") ? country.toLowerCase(Locale.ROOT) : "gb";
        this.pageSize = Math.max(1, Math.min(pageSize, 50));
        this.sourceEnabled = sourceEnabled;
    }

    @Override public String key() { return "ADZUNA"; }
    @Override public String displayName() { return "Adzuna"; }
    @Override public boolean enabled() { return sourceEnabled && !appId.isBlank() && !appKey.isBlank(); }

    @Override
    public List<DiscoveredJobDraft> fetch() {
        if (!enabled()) return List.of();
        return executor.execute(key(), this::fetchFirstPage);
    }

    private List<DiscoveredJobDraft> fetchFirstPage() {
        JsonNode response = client.get().uri(builder -> builder
                        .scheme("https").host("api.adzuna.com")
                        .path("/v1/api/jobs/{country}/search/1")
                        .queryParam("app_id", appId).queryParam("app_key", appKey)
                        .queryParam("results_per_page", pageSize).queryParam("content-type", "application/json")
                        .build(country))
                .retrieve().bodyToMono(JsonNode.class).block();
        if (response == null || !response.path("results").isArray()) return List.of();
        List<DiscoveredJobDraft> jobs = new ArrayList<>();
        for (JsonNode row : response.path("results")) {
            String id = text(row, "id");
            String title = text(row, "title");
            String company = row.path("company").path("display_name").asText("");
            String url = text(row, "redirect_url");
            if (id.isBlank() || title.isBlank() || company.isBlank()
                    || !url.startsWith("https://") && !url.startsWith("http://")) continue;
            String description = text(row, "description");
            String location = row.path("location").path("display_name").asText("");
            String searchable = (title + " " + description + " " + location).toLowerCase(Locale.ROOT);
            Integer min = row.path("salary_min").isNumber() ? nonNegative(row.path("salary_min").asDouble()) : null;
            Integer max = row.path("salary_max").isNumber() ? nonNegative(row.path("salary_max").asDouble()) : null;
            if (min != null && max != null && min > max) { min = null; max = null; }
            String created = text(row, "created");
            Instant posted = null;
            try { if (!created.isBlank()) posted = Instant.parse(created); } catch (RuntimeException ignored) { }
            jobs.add(new DiscoveredJobDraft(id, JobText.plainText(title, 200), JobText.plainText(company, 200),
                    JobText.plainText(location, 200), searchable.contains("remote"), min, max,
                    JobText.plainText(description, 8_000), url, posted));
        }
        return List.copyOf(jobs);
    }

    private int nonNegative(double value) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, Math.round(value)));
    }

    private String text(JsonNode row, String name) {
        JsonNode value = row.get(name);
        return value == null || value.isNull() ? "" : value.asText("");
    }
}
