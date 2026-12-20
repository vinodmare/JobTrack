package com.jobtrack.user.service;

import com.jobtrack.notification.email.MailQueueService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Keeps a one-way user-agent fingerprint for new-device alerts; client IPs are never persisted. */
@Service
public class AccountSecurityNotifications {
    private final JdbcTemplate jdbc;
    private final MailQueueService mailQueue;
    private final String appUrl;

    public AccountSecurityNotifications(JdbcTemplate jdbc, MailQueueService mailQueue,
                                        @Value("${app.notifications.public-base-url:http://localhost:3000}") String appUrl) {
        this.jdbc = jdbc;
        this.mailQueue = mailQueue;
        this.appUrl = appUrl.replaceAll("/+$", "");
    }

    public void recordSuccessfulLogin(long userId, String userAgent) {
        String normalized = normalize(userAgent);
        if (normalized.isBlank()) return;
        String hash = sha256(normalized);
        var now = java.sql.Timestamp.from(java.time.Instant.now());
        if (jdbc.update("UPDATE known_login_devices SET last_seen_at=? WHERE user_id=? AND device_hash=?", now, userId, hash) > 0) return;
        if (jdbc.update("INSERT IGNORE INTO known_login_devices(user_id,device_hash,first_seen_at,last_seen_at) VALUES(?,?,?,?)",
                userId, hash, now, now) == 1) {
            mailQueue.enqueue(userId, "NEW_LOGIN_ALERT", "New sign-in to your JobTrack account",
                    "A sign-in from a browser or device not seen before just used your account. If this was not you, change your password and use Log out all devices in Profile.",
                    "new-login:" + hash, "Review account security", appUrl + "/profile");
        }
    }

    public void passwordChanged(long userId) {
        mailQueue.enqueue(userId, "PASSWORD_CHANGE_ALERT", "Your JobTrack password changed",
                "The password for your JobTrack account was changed. If you did not make this change, reset your password and log out all devices.",
                "password-change:" + UUID.randomUUID(), "Review account security", appUrl + "/profile");
    }

    private static String normalize(String value) {
        if (value == null) return "";
        String normalized = value.replaceAll("[\\p{Cntrl}]", " ").toLowerCase(java.util.Locale.ROOT)
                .replaceAll("/[0-9.]+", "").replaceAll("\\s+", " ").strip();
        return normalized.substring(0, Math.min(512, normalized.length()));
    }

    private static String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 unavailable", ex); }
    }
}
