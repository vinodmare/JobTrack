package com.jobtrack.notification.email;

import com.jobtrack.notification.digest.UnsubscribeToken;
import com.jobtrack.user.entity.User;
import com.jobtrack.user.repository.UserRepository;
import jakarta.mail.internet.MimeMessage;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Durable, idempotent email outbox. API workflows only enqueue; this worker retries SMTP in the background. */
@Service
public class MailQueueService {
    private static final Logger log = LoggerFactory.getLogger(MailQueueService.class);
    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final JavaMailSender sender;
    private final UnsubscribeToken unsubscribe;
    private final boolean enabled;
    private final String from;
    private final String apiUrl;
    private final String appUrl;

    public MailQueueService(JdbcTemplate jdbc, UserRepository users, JavaMailSender sender, UnsubscribeToken unsubscribe,
                            @Value("${app.notifications.mail-enabled:false}") boolean enabled,
                            @Value("${app.notifications.from:no-reply@jobtrack.local}") String from,
                            @Value("${app.notifications.public-api-url:http://localhost:8080}") String apiUrl,
                            @Value("${app.notifications.public-base-url:http://localhost:3000}") String appUrl) {
        this.jdbc = jdbc; this.users = users; this.sender = sender; this.unsubscribe = unsubscribe;
        this.enabled = enabled; this.from = from; this.apiUrl = apiUrl.replaceAll("/+$", "");
        this.appUrl = appUrl.replaceAll("/+$", "");
    }

    @Transactional
    public Long enqueue(long userId, String category, String subject, String message, String dedupeKey) {
        return enqueue(userId, category, subject, message, dedupeKey, "Open JobTrack", appUrl + "/dashboard");
    }

    @Transactional
    public Long enqueue(long userId, String category, String subject, String message, String dedupeKey,
                        String actionLabel, String actionUrl) {
        if (!enabled) return null;
        try {
        User user = users.findById(userId).orElse(null);
        if (user == null || !allowed(userId, category)) return null;
        String safeSubject = clean(subject, 200);
        String text = clean(message, 8_000);
        String safeLabel = clean(actionLabel, 40);
        String safeActionUrl = safeHttpUrl(actionUrl) ? actionUrl : appUrl + "/dashboard";
        String unsubscribeUrl = apiUrl + "/api/notifications/unsubscribe?token=" + unsubscribe.create(userId);
        String html = "<!doctype html><html><body style=\"margin:0;background:#f3f6fb;font-family:Arial,sans-serif;color:#142b46\"><main style=\"max-width:620px;margin:32px auto;padding:32px;background:#fff;border:1px solid #e3eaf3;border-radius:16px\"><div style=\"font-size:12px;font-weight:700;letter-spacing:2px;color:#2563eb\">JOBTRACK</div><h1 style=\"font-size:24px;margin:22px 0 14px\">" + escape(safeSubject) + "</h1><div style=\"font-size:15px;line-height:1.7;color:#51657c\">" + escape(text).replace("\n", "<br>") + "</div><p style=\"margin:26px 0\"><a style=\"display:inline-block;padding:12px 18px;border-radius:9px;background:#2563eb;color:white;text-decoration:none;font-weight:700\" href=\"" + escape(safeActionUrl) + "\">" + escape(safeLabel) + "</a></p><hr style=\"border:0;border-top:1px solid #e8edf4\"><p style=\"font-size:12px;color:#8090a3\">Manage email preferences or <a href=\"" + escape(unsubscribeUrl) + "\">unsubscribe</a>.</p></main></body></html>";
        html = html.replace("Manage email preferences", "<a href=\"" + escape(appUrl + "/notifications") + "\">Manage email preferences</a>");
        jdbc.update("INSERT IGNORE INTO mail_queue(user_id,category,recipient_email,subject,html_body,text_body,dedupe_key,status,attempts,next_attempt_at,updated_at) VALUES(?,?,?,?,?,?,?,'PENDING',0,?,?)",
                userId, category, user.getEmail(), safeSubject, html, text + "\n\n" + safeLabel + ": " + safeActionUrl + "\nManage preferences: " + appUrl + "/notifications\nUnsubscribe: " + unsubscribeUrl,
                dedupeKey, java.sql.Timestamp.from(Instant.now()), java.sql.Timestamp.from(Instant.now()));
        if (dedupeKey == null) return null;
        return jdbc.query("SELECT id FROM mail_queue WHERE user_id=? AND dedupe_key=?", rs -> rs.next() ? rs.getLong(1) : null,
                userId, dedupeKey);
        } catch (RuntimeException ex) {
            log.warn("Email could not be added to the delivery queue: category={}", category);
            return null;
        }
    }

    public boolean isEnabled() { return enabled; }

    @Scheduled(fixedDelayString = "${app.notifications.mail-poll-ms:5000}", initialDelayString = "${app.notifications.mail-initial-delay-ms:10000}")
    public void dispatch() {
        if (!enabled) return;
        java.sql.Timestamp now = java.sql.Timestamp.from(Instant.now());
        java.sql.Timestamp staleBefore = java.sql.Timestamp.from(Instant.now().minus(10, ChronoUnit.MINUTES));
        List<MailRow> due = jdbc.query("SELECT id,user_id,category,recipient_email,subject,html_body,text_body,attempts FROM mail_queue WHERE (status='PENDING' AND next_attempt_at<=?) OR (status='PROCESSING' AND updated_at<?) ORDER BY id LIMIT 20",
                (rs, row) -> new MailRow(rs.getLong("id"), rs.getLong("user_id"), rs.getString("category"), rs.getString("recipient_email"), rs.getString("subject"), rs.getString("html_body"), rs.getString("text_body"), rs.getInt("attempts")),
                now, staleBefore);
        for (MailRow mail : due) deliver(mail);
    }

    private void deliver(MailRow mail) {
        Instant now = Instant.now();
        java.sql.Timestamp staleBefore = java.sql.Timestamp.from(now.minus(10, ChronoUnit.MINUTES));
        if (jdbc.update("UPDATE mail_queue SET status='PROCESSING',attempts=attempts+1,updated_at=? WHERE id=? AND (status='PENDING' OR (status='PROCESSING' AND updated_at<?))",
                java.sql.Timestamp.from(now), mail.id(), staleBefore) != 1) return;
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from); helper.setTo(mail.recipient()); helper.setSubject(mail.subject()); helper.setText(mail.textBody(), mail.htmlBody());
            sender.send(message);
            jdbc.update("UPDATE mail_queue SET status='SENT',sent_at=?,updated_at=? WHERE id=?", java.sql.Timestamp.from(Instant.now()), java.sql.Timestamp.from(Instant.now()), mail.id());
            logAttempt(mail, "SENT", null);
        } catch (Exception ex) {
            int attempts = mail.attempts() + 1;
            boolean finalAttempt = attempts >= 5;
            String status = finalAttempt ? "FAILED" : "PENDING";
            long retryMinutes = switch (attempts) { case 1 -> 2; case 2 -> 5; case 3 -> 15; default -> 60; };
            jdbc.update("UPDATE mail_queue SET status=?,next_attempt_at=?,updated_at=? WHERE id=?",
                    status, java.sql.Timestamp.from(Instant.now().plus(retryMinutes, ChronoUnit.MINUTES)), java.sql.Timestamp.from(Instant.now()), mail.id());
            logAttempt(mail, finalAttempt ? "FAILED" : "RETRY", ex.getClass().getSimpleName());
            log.warn("Email delivery {} for queue id {}", finalAttempt ? "failed after retries" : "will retry", mail.id());
        }
    }

    private void logAttempt(MailRow mail, String status, String error) {
        jdbc.update("INSERT INTO mail_logs(user_id,type,status,timestamp,error,queue_id) VALUES(?,?,?,?,?,?)",
                mail.userId(), mail.category(), status, java.sql.Timestamp.from(Instant.now()), error, mail.id());
    }

    private boolean allowed(long userId, String category) {
        String column = switch (category) {
            case "WELCOME" -> "welcome_email";
            case "APPLICATION_ACTIVITY" -> "application_activity";
            case "RESUME_ACTIVITY" -> "resume_activity";
            case "PERFECT_MATCH" -> "strong_matches";
            case "NEW_LOGIN_ALERT" -> "new_login_alerts";
            case "PASSWORD_CHANGE_ALERT" -> "password_change_alerts";
            default -> null;
        };
        if (column == null) return true;
        List<Boolean> values = jdbc.query("SELECT " + column + " FROM notification_preferences WHERE user_id=?", (rs, row) -> rs.getBoolean(1), userId);
        return values.isEmpty() ? category.equals("WELCOME") || category.equals("PASSWORD_RESET")
                || category.equals("NEW_LOGIN_ALERT") || category.equals("PASSWORD_CHANGE_ALERT") : values.getFirst();
    }

    private static String clean(String value, int max) {
        String cleaned = value == null ? "" : value.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "").strip();
        return cleaned.length() <= max ? cleaned : cleaned.substring(0, max);
    }
    private static String escape(String value) { return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;"); }
    private static boolean safeHttpUrl(String value) { return value != null && value.matches("(?i)^https?://[^\\s<>\"']+$"); }
    private record MailRow(long id, long userId, String category, String recipient, String subject, String htmlBody, String textBody, int attempts) { }
}
