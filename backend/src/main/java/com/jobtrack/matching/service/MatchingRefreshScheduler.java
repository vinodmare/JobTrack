package com.jobtrack.matching.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class MatchingRefreshScheduler {
    private final MatchingRefreshWorker worker;

    public MatchingRefreshScheduler(MatchingRefreshWorker worker) { this.worker = worker; }

    @Scheduled(fixedDelayString = "${app.matching.refresh-delay-ms:900000}", initialDelayString = "${app.matching.initial-delay-ms:60000}")
    public void refresh() { worker.refreshAll(); }
}
