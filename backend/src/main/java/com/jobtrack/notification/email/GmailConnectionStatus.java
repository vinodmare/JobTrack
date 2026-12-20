package com.jobtrack.notification.email;

import java.time.Instant;

public record GmailConnectionStatus(boolean connected, Instant lastSyncAt) { }
