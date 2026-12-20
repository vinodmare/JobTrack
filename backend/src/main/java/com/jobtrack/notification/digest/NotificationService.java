package com.jobtrack.notification.digest;

import com.jobtrack.exception.BadRequestException;
import com.jobtrack.user.entity.User;
import com.jobtrack.user.repository.UserRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.WeekFields;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final JavaMailSender mail;
    private final UnsubscribeToken unsubscribeToken;
    private final boolean mailEnabled;
    private final String from;
    private final String apiBaseUrl;
    private com.jobtrack.notification.email.MailQueueService mailQueue;

    public NotificationService(JdbcTemplate jdbc, UserRepository users, JavaMailSender mail,
                               UnsubscribeToken unsubscribeToken,
                               @Value("${app.notifications.mail-enabled:false}") boolean mailEnabled,
                               @Value("${app.notifications.from:no-reply@jobtrack.local}") String from,
                               @Value("${app.notifications.public-api-url:http://localhost:8080}") String apiBaseUrl) {
        this.jdbc = jdbc; this.users = users; this.mail = mail; this.unsubscribeToken = unsubscribeToken;
        this.mailEnabled = mailEnabled; this.from = from; this.apiBaseUrl = apiBaseUrl.replaceAll("/+$", "");
    }

    @Autowired
    void setMailQueue(com.jobtrack.notification.email.MailQueueService mailQueue) { this.mailQueue = mailQueue; }

    @Transactional(readOnly = true)
    public NotificationPreferencesResponse preferences(long userId) {
        List<NotificationPreferencesResponse> rows = jdbc.query("SELECT digest_enabled,welcome_email,application_activity,resume_activity,follow_up_reminders,interview_reminders,weekly_summary,strong_matches,new_login_alerts,password_change_alerts,updated_at FROM notification_preferences WHERE user_id=?",
                (rs, row) -> new NotificationPreferencesResponse(rs.getBoolean(1), rs.getBoolean(2), rs.getBoolean(3), rs.getBoolean(4), rs.getBoolean(5), rs.getBoolean(6), rs.getBoolean(7), rs.getBoolean(8), rs.getBoolean(9), rs.getBoolean(10), rs.getTimestamp(11).toInstant()), userId);
        return rows.isEmpty() ? new NotificationPreferencesResponse(false, true, false, false, true, true, false, false, true, true, null) : rows.getFirst();
    }

    @Transactional
    public NotificationPreferencesResponse update(long userId, NotificationPreferencesRequest request) {
        Instant now = Instant.now();
        NotificationPreferencesResponse current = preferences(userId);
        boolean welcome = request.welcomeEmail() == null ? current.welcomeEmail() : request.welcomeEmail();
        boolean activity = request.applicationActivity() == null ? current.applicationActivity() : request.applicationActivity();
        boolean resume = request.resumeActivity() == null ? current.resumeActivity() : request.resumeActivity();
        boolean loginAlerts = request.newLoginAlerts() == null ? current.newLoginAlerts() : request.newLoginAlerts();
        boolean passwordAlerts = request.passwordChangeAlerts() == null ? current.passwordChangeAlerts() : request.passwordChangeAlerts();
        jdbc.update("INSERT INTO notification_preferences(user_id,digest_enabled,welcome_email,application_activity,resume_activity,follow_up_reminders,interview_reminders,weekly_summary,strong_matches,new_login_alerts,password_change_alerts,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?) "
                        + "ON DUPLICATE KEY UPDATE digest_enabled=VALUES(digest_enabled),welcome_email=VALUES(welcome_email),application_activity=VALUES(application_activity),resume_activity=VALUES(resume_activity),follow_up_reminders=VALUES(follow_up_reminders),interview_reminders=VALUES(interview_reminders),weekly_summary=VALUES(weekly_summary),strong_matches=VALUES(strong_matches),new_login_alerts=VALUES(new_login_alerts),password_change_alerts=VALUES(password_change_alerts),updated_at=VALUES(updated_at)",
                userId, request.digestEnabled(), welcome, activity, resume, request.followUpReminders(), request.interviewReminders(), request.weeklySummary(), request.strongMatches(), loginAlerts, passwordAlerts, java.sql.Timestamp.from(now));
        return new NotificationPreferencesResponse(request.digestEnabled(), welcome, activity, resume, request.followUpReminders(), request.interviewReminders(), request.weeklySummary(), request.strongMatches(), loginAlerts, passwordAlerts, now);
    }

    public void unsubscribe(String token) {
        Long userId = unsubscribeToken.userId(token);
        if (userId == null) throw new BadRequestException("Unsubscribe link is invalid");
        jdbc.update("UPDATE notification_preferences SET digest_enabled=FALSE,welcome_email=FALSE,application_activity=FALSE,resume_activity=FALSE,follow_up_reminders=FALSE,interview_reminders=FALSE,weekly_summary=FALSE,strong_matches=FALSE,new_login_alerts=FALSE,password_change_alerts=FALSE,updated_at=? WHERE user_id=?",
                java.sql.Timestamp.from(Instant.now()), userId);
    }

    public void dispatchScheduledDigests() {
        if (!mailEnabled) return;
        List<Long> userIds = jdbc.query("SELECT user_id FROM notification_preferences WHERE digest_enabled=TRUE ORDER BY user_id", (rs, row) -> rs.getLong(1));
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (long userId : userIds) {
            NotificationPreferencesResponse prefs = preferences(userId);
            String body = buildBody(userId, prefs, today);
            if (!body.isBlank()) {
                String key = "daily:" + today;
                if (reserve(userId, key, "DAILY")) send(userId, key, "Your JobTrack daily update", body);
            }
            if (today.getDayOfWeek() == java.time.DayOfWeek.MONDAY && prefs.weeklySummary()) {
                String weekly = weeklyBody(userId);
                String weekKey = "weekly:" + today.get(WeekFields.ISO.weekBasedYear()) + ":" + today.get(WeekFields.ISO.weekOfWeekBasedYear());
                if (!weekly.isBlank() && reserve(userId, weekKey, "WEEKLY"))
                    send(userId, weekKey, "Your JobTrack weekly summary", weekly);
            }
        }
    }

    private String buildBody(long userId, NotificationPreferencesResponse prefs, LocalDate today) {
        StringBuilder body = new StringBuilder("Here is your JobTrack update.\n\n");
        boolean hasContent = false;
        if (prefs.followUpReminders()) {
            int count = count("SELECT COUNT(*) FROM job_applications WHERE user_id=? AND archived_at IS NULL AND next_follow_up_date<=?", userId,
                    java.sql.Date.valueOf(today));
            if (count > 0) { body.append("Follow-ups due today or overdue: ").append(count).append(".\n"); hasContent = true; }
        }
        if (prefs.interviewReminders()) {
            int count = count("SELECT COUNT(*) FROM interviews i JOIN job_applications a ON a.id=i.application_id WHERE a.user_id=? AND a.archived_at IS NULL AND i.scheduled_at BETWEEN ? AND ?", userId,
                    java.sql.Timestamp.from(Instant.now()), java.sql.Timestamp.from(Instant.now().plus(7, java.time.temporal.ChronoUnit.DAYS)));
            if (count > 0) { body.append("Upcoming interviews in the next 7 days: ").append(count).append(".\n"); hasContent = true; }
        }
        if (prefs.strongMatches()) {
            int count = count("SELECT COUNT(*) FROM job_matches WHERE user_id=? AND score>=80 AND computed_at>=?", userId,
                    java.sql.Timestamp.from(Instant.now().minus(1, java.time.temporal.ChronoUnit.DAYS)));
            if (count > 0) { body.append("New strong job matches (80% or higher): ").append(count).append(".\n"); hasContent = true; }
        }
        if (!hasContent) return "";
        body.append("\nReview your applications and matches in JobTrack.\n\nUnsubscribe from email digests: ")
                .append(apiBaseUrl).append("/api/notifications/unsubscribe?token=").append(unsubscribeToken.create(userId));
        return body.toString();
    }

    private String weeklyBody(long userId) {
        int applications = count("SELECT COUNT(*) FROM job_applications WHERE user_id=? AND archived_at IS NULL AND created_at>=?", userId,
                java.sql.Timestamp.from(Instant.now().minus(7, java.time.temporal.ChronoUnit.DAYS)));
        int interviews = count("SELECT COUNT(*) FROM interviews i JOIN job_applications a ON a.id=i.application_id WHERE a.user_id=? AND i.scheduled_at>=?", userId,
                java.sql.Timestamp.from(Instant.now().minus(7, java.time.temporal.ChronoUnit.DAYS)));
        int offers = count("SELECT COUNT(*) FROM job_applications WHERE user_id=? AND archived_at IS NULL AND status='OFFER' AND updated_at>=?", userId,
                java.sql.Timestamp.from(Instant.now().minus(7, java.time.temporal.ChronoUnit.DAYS)));
        if (applications == 0 && interviews == 0 && offers == 0) return "";
        return "Your last 7 days in JobTrack:\nNew applications: " + applications + "\nInterviews: " + interviews + "\nOffers: " + offers
                + "\n\nKeep your tracker up to date to see useful trends.\n\nUnsubscribe from email digests: "
                + apiBaseUrl + "/api/notifications/unsubscribe?token=" + unsubscribeToken.create(userId);
    }

    private int count(String sql, Object... args) { Integer result = jdbc.queryForObject(sql, Integer.class, args); return result == null ? 0 : result; }
    private boolean reserve(long userId, String key, String category) {
        return jdbc.update("INSERT IGNORE INTO notification_deliveries(user_id,delivery_key,category,reserved_at) VALUES(?,?,?,?)",
                userId, key, category, java.sql.Timestamp.from(Instant.now())) == 1;
    }

    private void send(long userId, String key, String subject, String body) {
        if (mailQueue != null) {
            mailQueue.enqueue(userId, key.startsWith("weekly:") ? "WEEKLY_SUMMARY" : "DAILY_DIGEST", subject, body, key);
            return;
        }
        User user = users.findById(userId).orElse(null);
        if (user == null) return;
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from); message.setTo(user.getEmail()); message.setSubject(subject); message.setText(body);
            mail.send(message);
            jdbc.update("UPDATE notification_deliveries SET sent_at=? WHERE user_id=? AND delivery_key=?",
                    java.sql.Timestamp.from(Instant.now()), userId, key);
        } catch (RuntimeException ex) {
            // Delivery keys are reserved before the external side effect: automatic retries cannot send duplicates.
            log.warn("Notification delivery failed: userId={}, categoryKey={}", userId, key);
        }
    }
}
