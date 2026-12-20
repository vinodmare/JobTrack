package com.jobtrack.notification.digest;

import jakarta.validation.constraints.NotNull;

public record NotificationPreferencesRequest(@NotNull Boolean digestEnabled,
                                             Boolean welcomeEmail,
                                             Boolean applicationActivity,
                                             Boolean resumeActivity,
                                             @NotNull Boolean followUpReminders,
                                             @NotNull Boolean interviewReminders,
                                             @NotNull Boolean weeklySummary,
                                             @NotNull Boolean strongMatches,
                                             Boolean newLoginAlerts,
                                             Boolean passwordChangeAlerts) {
    public NotificationPreferencesRequest(Boolean digestEnabled, Boolean welcomeEmail,
                                          Boolean applicationActivity, Boolean resumeActivity,
                                          Boolean followUpReminders, Boolean interviewReminders,
                                          Boolean weeklySummary, Boolean strongMatches) {
        this(digestEnabled, welcomeEmail, applicationActivity, resumeActivity, followUpReminders,
                interviewReminders, weeklySummary, strongMatches, null, null);
    }
}
