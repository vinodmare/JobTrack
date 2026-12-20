package com.jobtrack.jobs.source;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Component
public class ArbeitnowJobSource implements JobSource {
    private static final int MAX_PAGES = 3;
    private final WebClient client;
    private final JobSourceExecutor executor;
    private final boolean sourceEnabled;

    public ArbeitnowJobSource(WebClient jobSourceWebClient, JobSourceExecutor executor,
                              @Value("${app.job-discovery.sources.arbeitnow.enabled:false}") boolean sourceEnabled) {
        this.client = jobSourceWebClient;
        this.executor = executor;
        this.sourceEnabled = sourceEnabled;
    }

    @Override public String key() { return "ARBEITNOW"; }
    @Override public String displayName() { return "Arbeitnow"; }
    @Override public boolean enabled() { return sourceEnabled; }

    @Override
    public List<DiscoveredJobDraft> fetch() {
        if (!enabled()) return List.of();
        return executor.execute(key(), this::fetchPages);
    }

    private List<DiscoveredJobDraft> fetchPages() {
        List<DiscoveredJobDraft> jobs = new ArrayList<>();
        for (int page = 1; page <= MAX_PAGES; page++) {
            JsonNode response = client.get().uri("https://www.arbeitnow.com/api/job-board-api?page={page}", page)
                    .retrieve().bodyToMono(JsonNode.class).block();
            if (response == null || !response.path("data").isArray() || response.path("data").isEmpty()) break;
            for (JsonNode row : response.path("data")) {
                String slug = text(row, "slug");
                String url = text(row, "url");
                String externalId = slug.isBlank() ? url : slug;
                if (externalId.isBlank() || text(row, "title").isBlank() || text(row, "company_name").isBlank()
                        || !url.startsWith("https://") && !url.startsWith("http://")) continue;
                long createdAt = row.path("created_at").asLong(0);
                jobs.add(new DiscoveredJobDraft(externalId, JobText.plainText(text(row, "title"), 200),
                        JobText.plainText(text(row, "company_name"), 200), JobText.plainText(text(row, "location"), 200),
                        row.path("remote").asBoolean(false), null, null,
                        JobText.plainText(text(row, "description"), 8_000), url,
                        createdAt > 0 ? Instant.ofEpochSecond(createdAt) : null));
            }
        }
        return List.copyOf(jobs);
    }

    private String text(JsonNode row, String name) {
        JsonNode value = row.get(name);
        return value == null || value.isNull() ? "" : value.asText("");
    }
}
