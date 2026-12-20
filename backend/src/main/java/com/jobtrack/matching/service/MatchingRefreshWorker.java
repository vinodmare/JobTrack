package com.jobtrack.matching.service;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
public class MatchingRefreshWorker {
    private final MatchingService matching;

    public MatchingRefreshWorker(MatchingService matching) { this.matching = matching; }

    @Async("matchingExecutor")
    public void refreshAll() { matching.refreshAll(); }
}
