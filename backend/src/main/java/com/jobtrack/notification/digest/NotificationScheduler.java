package com.jobtrack.notification.digest;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class NotificationScheduler {
    private final NotificationService notifications;
    public NotificationScheduler(NotificationService notifications) { this.notifications = notifications; }
    @Scheduled(cron = "0 0 9 * * *", zone = "UTC")
    public void dispatch() { notifications.dispatchScheduledDigests(); }
}
