package com.jobtrack.jobs.source;

import com.jobtrack.jobs.service.JSearchService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Rotates through configured Bengaluru search terms so scheduled polling stays within provider quotas. */
@Component
public class JSearchJobSource implements JobSource {
    private final JSearchService jsearch;
    private final boolean enabled;
    private final String location;
    private final String country;
    private final List<String> terms;
    private final int queriesPerRun;
    private final AtomicInteger nextTerm = new AtomicInteger();

    public JSearchJobSource(JSearchService jsearch,
                            @Value("${app.jsearch.discovery.enabled:false}") boolean enabled,
                            @Value("${app.jsearch.discovery.location:Bengaluru, Karnataka, India}") String location,
                            @Value("${app.jsearch.discovery.country:in}") String country,
                            @Value("${app.jsearch.discovery.terms:Java Developer,Java Backend Developer,Java Full Stack Developer,Spring Boot Developer,Software Engineer,Junior Software Developer,Graduate Engineer Trainee,Associate Software Engineer,Python Developer,SQL Developer}") String terms,
                            @Value("${app.jsearch.discovery.queries-per-run:1}") int queriesPerRun) {
        this.jsearch = jsearch;
        this.enabled = enabled;
        this.location = location;
        this.country = country;
        this.terms = terms == null ? List.of() : terms.lines()
                .flatMap(line -> java.util.Arrays.stream(line.split(",")))
                .map(String::strip).filter(term -> !term.isBlank()).distinct().toList();
        this.queriesPerRun = Math.max(1, Math.min(queriesPerRun, 10));
    }

    @Override public String key() { return "JSEARCH"; }
    @Override public String displayName() { return "JSearch"; }
    @Override public boolean enabled() { return enabled && jsearch.isConfigured() && !terms.isEmpty(); }

    @Override
    public List<DiscoveredJobDraft> fetch() {
        if (!enabled()) return List.of();
        int count = Math.min(queriesPerRun, terms.size());
        int start = Math.floorMod(nextTerm.getAndAdd(count), terms.size());
        LinkedHashMap<String, DiscoveredJobDraft> unique = new LinkedHashMap<>();
        for (int offset = 0; offset < count; offset++) {
            String term = terms.get((start + offset) % terms.size());
            for (DiscoveredJobDraft job : jsearch.fetchForDiscovery(term, location, country)) {
                unique.putIfAbsent(job.externalId(), job);
            }
        }
        return List.copyOf(new ArrayList<>(unique.values()));
    }
}
