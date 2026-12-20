package com.jobtrack.user.service;

import com.jobtrack.user.dto.AuthResponse;
import com.jobtrack.user.dto.LoginRequest;
import com.jobtrack.user.dto.RefreshRequest;
import com.jobtrack.user.dto.RegisterRequest;
import com.jobtrack.user.dto.UserResponse;
import com.jobtrack.user.dto.DeleteAccountRequest;
import com.jobtrack.user.dto.ChangePasswordRequest;
import com.jobtrack.user.entity.User;
import com.jobtrack.exception.ConflictException;
import com.jobtrack.exception.UnauthorizedException;
import com.jobtrack.user.entity.RefreshToken;
import com.jobtrack.user.repository.RefreshTokenRepository;
import com.jobtrack.user.repository.UserRepository;
import com.jobtrack.resume.service.ResumeDataCleanup;
import com.jobtrack.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String BAD_CREDENTIALS = "Invalid email or password";

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final LoginAttemptThrottle throttle;
    private final ResumeDataCleanup resumeDataCleanup;
    // Compared against when the email is unknown, so "unknown email" and "wrong password" take similar time.
    private final String dummyHash;
    private com.jobtrack.notification.email.MailQueueService mailQueue;
    private AccountSecurityNotifications accountSecurity;

    public AuthService(UserRepository users, RefreshTokenRepository refreshTokens, PasswordEncoder encoder,
                       JwtService jwt, LoginAttemptThrottle throttle, ResumeDataCleanup resumeDataCleanup) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.encoder = encoder;
        this.jwt = jwt;
        this.throttle = throttle;
        this.resumeDataCleanup = resumeDataCleanup;
        this.dummyHash = encoder.encode("not-a-real-password");
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setMailQueue(com.jobtrack.notification.email.MailQueueService mailQueue) { this.mailQueue = mailQueue; }

    @org.springframework.beans.factory.annotation.Autowired
    void setAccountSecurity(AccountSecurityNotifications accountSecurity) { this.accountSecurity = accountSecurity; }

    @Transactional
    public AuthResponse register(RegisterRequest request, String userAgent) {
        ensureBcryptLength(request.password());
        String email = normalize(request.email());
        if (users.existsByEmail(email)) {
            throw new ConflictException("Email is already registered");
        }
        User saved = users.save(new User(request.name().trim(), email, encoder.encode(request.password())));
        if (mailQueue != null) mailQueue.enqueue(saved.getId(), "WELCOME", "Thanks for registering with JobTrack",
                "Thanks for creating your JobTrack account. Start by adding an application, uploading a resume, and setting your next follow-up.",
                "welcome:" + saved.getId());
        return tokensFor(saved, UUID.randomUUID().toString(), userAgent);
    }

    @Transactional
    public AuthResponse login(LoginRequest request, String remoteAddress, String userAgent) {
        String email = normalize(request.email());
        throttle.beginAttempt(remoteAddress, email);
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            encoder.matches("invalid", dummyHash);
            throw new UnauthorizedException(BAD_CREDENTIALS);
        }
        User user = users.findByEmail(email).orElse(null);
        if (user == null) {
            encoder.matches(request.password(), dummyHash);
            throw new UnauthorizedException(BAD_CREDENTIALS);
        }
        if (!encoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException(BAD_CREDENTIALS);
        }
        throttle.recordSuccess(remoteAddress, email);
        if (accountSecurity != null) accountSecurity.recordSuccessfulLogin(user.getId(), userAgent);
        return tokensFor(user, UUID.randomUUID().toString(), userAgent);
    }

    @Transactional
    public AuthResponse changePassword(Long userId, ChangePasswordRequest request, String userAgent) {
        User user = users.findByIdForUpdate(userId)
                .orElseThrow(() -> new UnauthorizedException("Authentication required"));
        if (request.currentPassword().getBytes(StandardCharsets.UTF_8).length > 72
                || !encoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new UnauthorizedException(BAD_CREDENTIALS);
        }
        validateNewPassword(request.newPassword(), user);
        return replacePassword(user, request.newPassword(), userAgent);
    }

    @Transactional
    public AuthResponse resetPassword(Long userId, String newPassword, String userAgent) {
        User user = users.findByIdForUpdate(userId)
                .orElseThrow(() -> new UnauthorizedException("Password reset is invalid or expired"));
        validateNewPassword(newPassword, user);
        return replacePassword(user, newPassword, userAgent);
    }

    private AuthResponse replacePassword(User user, String newPassword, String userAgent) {
        user.setPasswordHash(encoder.encode(newPassword));
        refreshTokens.revokeAllForUser(user.getId(), Instant.now());
        if (accountSecurity != null) accountSecurity.passwordChanged(user.getId());
        return tokensFor(user, UUID.randomUUID().toString(), userAgent);
    }

    private void validateNewPassword(String newPassword, User user) {
        ensureBcryptLength(newPassword);
        if (encoder.matches(newPassword, user.getPasswordHash()))
            throw new com.jobtrack.exception.BadRequestException("Choose a password you have not used here", "newPassword");
    }

    @Transactional(noRollbackFor = RefreshTokenReuseException.class)
    public AuthResponse refresh(RefreshRequest request) {
        var parsed = jwt.parse(request.refreshToken(), JwtService.TokenType.REFRESH)
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired refresh token"));
        String hash = RefreshTokenHasher.sha256(request.refreshToken());
        RefreshToken current = refreshTokens.findByTokenHashForUpdate(hash)
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired refresh token"));
        Instant now = Instant.now();
        if (!current.getExpiresAt().isAfter(now) || !current.getUserId().equals(parsed.userId())) {
            throw new UnauthorizedException("Invalid or expired refresh token");
        }
        if (current.getRevokedAt() != null) {
            refreshTokens.revokeFamily(current.getFamilyId(), now);
            throw new RefreshTokenReuseException();
        }
        User user = users.findById(current.getUserId())
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired refresh token"));
        AuthResponse response = tokensFor(user, current.getFamilyId(), current.getUserAgent());
        String nextHash = RefreshTokenHasher.sha256(response.refreshToken());
        RefreshToken replacement = refreshTokens.findByTokenHashForUpdate(nextHash)
                .orElseThrow(() -> new IllegalStateException("New refresh-token session was not persisted"));
        current.revoke(now);
        current.replaceWith(replacement.getId());
        return response;
    }

    @Transactional
    public void logout(Long userId, RefreshRequest request) {
        refreshTokens.findByTokenHashAndUserId(RefreshTokenHasher.sha256(request.refreshToken()), userId)
                .ifPresent(token -> token.revoke(Instant.now()));
    }

    @Transactional
    public void logoutAll(Long userId) {
        refreshTokens.revokeAllForUser(userId, Instant.now());
    }

    @Transactional
    public void deleteAccount(Long userId, DeleteAccountRequest request) {
        User user = users.findByIdForUpdate(userId)
                .orElseThrow(() -> new UnauthorizedException("Authentication required"));
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72
                || !encoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException(BAD_CREDENTIALS);
        }
        resumeDataCleanup.deleteAllForUser(userId);
        users.delete(user);
        users.flush();
    }

    @Transactional(readOnly = true)
    public UserResponse me(Long userId) {
        return users.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> new UnauthorizedException("Authentication required"));
    }

    private AuthResponse tokensFor(User user, String familyId, String userAgent) {
        String accessToken = jwt.generateAccessToken(user);
        String refreshToken = jwt.generateRefreshToken(user);
        var parsed = jwt.parse(refreshToken, JwtService.TokenType.REFRESH)
                .orElseThrow(() -> new IllegalStateException("Generated refresh token did not validate"));
        String normalizedAgent = userAgent == null ? null : userAgent.replaceAll("[\\p{Cntrl}]", " ").trim();
        if (normalizedAgent != null && normalizedAgent.length() > 512) normalizedAgent = normalizedAgent.substring(0, 512);
        refreshTokens.save(new RefreshToken(user.getId(), RefreshTokenHasher.sha256(refreshToken), familyId,
                parsed.expiresAt(), normalizedAgent));
        return new AuthResponse(accessToken, refreshToken,
                "Bearer", jwt.accessTtlSeconds(), UserResponse.from(user));
    }

    private static void ensureBcryptLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new com.jobtrack.exception.BadRequestException(
                    "Password must be at most 72 UTF-8 bytes", "password");
        }
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
