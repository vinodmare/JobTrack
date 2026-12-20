package com.jobtrack.jobs.dto;

import java.time.Instant;

public record DiscoveredJobResponse(long id, String source, String sourceName, String title, String company,
                                    String location, boolean remote, Integer salaryMin, Integer salaryMax,
                                    String description, String url, Instant postedAt,
                                    String workArrangement, Instant fetchedAt) {
    public DiscoveredJobResponse(long id, String source, String sourceName, String title, String company,
                                 String location, boolean remote, Integer salaryMin, Integer salaryMax,
                                 String description, String url, Instant postedAt) {
        this(id, source, sourceName, title, company, location, remote, salaryMin, salaryMax,
                description, url, postedAt, remote ? "REMOTE" : "ONSITE", null);
    }
}
