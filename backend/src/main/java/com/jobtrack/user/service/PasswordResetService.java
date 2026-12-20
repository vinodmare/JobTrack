package com.jobtrack.user.service;

import com.jobtrack.exception.BadRequestException;
import com.jobtrack.exception.TooManyRequestsException;
import com.jobtrack.notification.email.MailQueueService;
import com.jobtrack.user.dto.PasswordResetConfirmRequest;
import com.jobtrack.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Single-use, short-lived password reset tokens are stored only as SHA-256 hashes. */
@Service
public class PasswordResetService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final AuthService auth;
    private final MailQueueService mailQueue;
    private final com.jobtrack.security.rate.RateLimitStore limits;
    private final String appUrl;

    public PasswordResetService(JdbcTemplate jdbc, UserRepository users, AuthService auth,
                                MailQueueService mailQueue, com.jobtrack.security.rate.RateLimitStore limits,
                                @Value("${app.notifications.public-base-url:http://localhost:3000}") String appUrl) {
        this.jdbc = jdbc; this.users = users; this.auth = auth; this.mailQueue = mailQueue;
        this.limits = limits; this.appUrl = appUrl.replaceAll("/+$", "");
    }

    @Transactional
    public void request(String email, String remoteAddress) {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        String limiterKey = sha256((remoteAddress == null ? "unknown" : remoteAddress) + "|" + normalized);
        long requests = limits.increment("jobtrack:password-reset:request:" + limiterKey, Duration.ofMinutes(15));
        if (requests > 5) throw new TooManyRequestsException("Too many password reset requests; try again later");
        users.findByEmail(normalized).ifPresent(user -> {
            byte[] bytes = new byte[32]; RANDOM.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            String tokenHash = sha256(token);
            Instant now = Instant.now();
            jdbc.update("UPDATE password_reset_tokens SET used_at=? WHERE user_id=? AND used_at IS NULL", java.sql.Timestamp.from(now), user.getId());
            jdbc.update("INSERT INTO password_reset_tokens(user_id,token_hash,created_at,expires_at) VALUES(?,?,?,?)",
                    user.getId(), tokenHash, java.sql.Timestamp.from(now), java.sql.Timestamp.from(now.plus(Duration.ofMinutes(30))));
            mailQueue.enqueue(user.getId(), "PASSWORD_RESET", "Reset your JobTrack password",
                    "Use this one-time link to set a new password. It expires in 30 minutes. If you did not request this, you can ignore this message.",
                    "password-reset:" + tokenHash, "Reset password", appUrl + "/reset-password?token=" + token);
        });
    }

    @Transactional
    public com.jobtrack.user.dto.AuthResponse confirm(PasswordResetConfirmRequest request, String remoteAddress, String userAgent) {
        String token = request.token().trim();
        if (!token.matches("[A-Za-z0-9_-]{40,64}")) throw new BadRequestException("Password reset link is invalid or expired", "token");
        String limiterKey = sha256(remoteAddress == null ? "unknown" : remoteAddress);
        long attempts = limits.increment("jobtrack:password-reset:confirm:" + limiterKey, Duration.ofMinutes(15));
        if (attempts > 10) throw new TooManyRequestsException("Too many password reset attempts; try again later");
        String tokenHash = sha256(token);
        var reset = jdbc.query("SELECT id,user_id,expires_at,used_at FROM password_reset_tokens WHERE token_hash=? FOR UPDATE",
                rs -> rs.next() ? new ResetToken(rs.getLong("id"), rs.getLong("user_id"),
                        rs.getTimestamp("expires_at").toInstant(), rs.getTimestamp("used_at") == null ? null : rs.getTimestamp("used_at").toInstant()) : null,
                tokenHash);
        Instant now = Instant.now();
        if (reset == null || reset.usedAt() != null || !reset.expiresAt().isAfter(now))
            throw new BadRequestException("Password reset link is invalid or expired", "token");
        if (jdbc.update("UPDATE password_reset_tokens SET used_at=? WHERE id=? AND used_at IS NULL AND expires_at>?",
                java.sql.Timestamp.from(now), reset.id(), java.sql.Timestamp.from(now)) != 1)
            throw new BadRequestException("Password reset link is invalid or expired", "token");
        return auth.resetPassword(reset.userId(), request.newPassword(), userAgent);
    }

    private static String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 unavailable", ex); }
    }

    private record ResetToken(long id, long userId, Instant expiresAt, Instant usedAt) { }
}
