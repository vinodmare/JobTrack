package com.jobtrack.jobs.dto;

import java.util.List;
import java.time.Instant;

public record JSearchPageResponse(List<JSearchJob> jobs, int page, boolean hasMore, String nextCursor, Instant fetchedAt) {
    public JSearchPageResponse(List<JSearchJob> jobs, int page, boolean hasMore, String nextCursor) {
        this(jobs, page, hasMore, nextCursor, Instant.now());
    }
    public JSearchPageResponse(List<JSearchJob> jobs, int page, boolean hasMore) {
        this(jobs, page, hasMore, null, Instant.now());
    }
}
