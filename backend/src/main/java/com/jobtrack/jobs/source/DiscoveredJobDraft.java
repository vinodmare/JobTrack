package com.jobtrack.jobs.source;

import java.time.Instant;

public record DiscoveredJobDraft(String externalId, String title, String company, String location,
                                 boolean remote, Integer salaryMin, Integer salaryMax,
                                 String description, String url, Instant postedAt, String workArrangement) {
    public DiscoveredJobDraft(String externalId, String title, String company, String location,
                              boolean remote, Integer salaryMin, Integer salaryMax,
                              String description, String url, Instant postedAt) {
        this(externalId, title, company, location, remote, salaryMin, salaryMax, description, url, postedAt,
                remote ? "REMOTE" : "ONSITE");
    }
}
