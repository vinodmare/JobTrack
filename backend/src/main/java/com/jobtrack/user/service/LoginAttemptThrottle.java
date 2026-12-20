package com.jobtrack.user.service;

import com.jobtrack.exception.TooManyRequestsException;
import com.jobtrack.security.rate.RateLimitStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** Shared throttle keyed by a hash of the immediate peer IP and normalized email. */
@Component
public class LoginAttemptThrottle {
    private final int maxAttempts;
    private final Duration window;
    private final RateLimitStore store;

    public LoginAttemptThrottle(LoginThrottleProperties properties, RateLimitStore store) {
        this.maxAttempts = properties.maxAttempts();
        this.window = Duration.ofMinutes(properties.windowMinutes());
        this.store = store;
    }

    /** Reserve an attempt before password verification so concurrent requests cannot bypass the limit. */
    public void beginAttempt(String remoteAddress, String normalizedEmail) {
        if (store.increment(key(remoteAddress, normalizedEmail), window) > maxAttempts) {
            throw new TooManyRequestsException("Too many failed sign-in attempts. Try again later.");
        }
    }

    public void recordSuccess(String remoteAddress, String normalizedEmail) {
        store.clear(key(remoteAddress, normalizedEmail));
    }

    private String key(String remoteAddress, String normalizedEmail) {
        String raw = (remoteAddress == null ? "unknown" : remoteAddress.trim()) + "\u0000"
                + normalizedEmail.trim().toLowerCase(Locale.ROOT);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return "jobtrack:login:" + java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }
}