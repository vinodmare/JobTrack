package com.jobtrack.notification.digest;

import java.time.Instant;

public record NotificationPreferencesResponse(boolean digestEnabled, boolean welcomeEmail,
                                               boolean applicationActivity, boolean resumeActivity,
                                               boolean followUpReminders,
                                               boolean interviewReminders, boolean weeklySummary,
                                               boolean strongMatches, boolean newLoginAlerts,
                                               boolean passwordChangeAlerts, Instant updatedAt) {
    public NotificationPreferencesResponse(boolean digestEnabled, boolean welcomeEmail,
                                           boolean applicationActivity, boolean resumeActivity,
                                           boolean followUpReminders, boolean interviewReminders,
                                           boolean weeklySummary, boolean strongMatches, Instant updatedAt) {
        this(digestEnabled, welcomeEmail, applicationActivity, resumeActivity, followUpReminders,
                interviewReminders, weeklySummary, strongMatches, true, true, updatedAt);
    }
}
