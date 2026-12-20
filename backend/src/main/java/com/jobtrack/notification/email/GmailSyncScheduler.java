package com.jobtrack.notification.email;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class GmailSyncScheduler {
    private final EmailTrackingService tracking;
    public GmailSyncScheduler(EmailTrackingService tracking) { this.tracking = tracking; }
    @Scheduled(initialDelayString = "${app.email.gmail.initial-delay-ms:300000}", fixedDelayString = "${app.email.gmail.sync-delay-ms:1800000}")
    public void sync() { tracking.syncConnectedUsers(); }
}
