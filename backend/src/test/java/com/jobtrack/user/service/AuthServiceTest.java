package com.jobtrack.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jobtrack.exception.UnauthorizedException;
import com.jobtrack.security.JwtService;
import com.jobtrack.resume.service.ResumeDataCleanup;
import com.jobtrack.user.dto.LoginRequest;
import com.jobtrack.user.dto.DeleteAccountRequest;
import com.jobtrack.user.entity.RefreshToken;
import com.jobtrack.user.entity.User;
import com.jobtrack.user.repository.RefreshTokenRepository;
import com.jobtrack.user.repository.UserRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

    @Test
    void loginNormalizesEmailAndPersistsOnlyTheRefreshTokenHash() {
        UserRepository users = mock(UserRepository.class);
        RefreshTokenRepository sessions = mock(RefreshTokenRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtService jwt = mock(JwtService.class);
        LoginAttemptThrottle throttle = mock(LoginAttemptThrottle.class);
        ResumeDataCleanup resumeDataCleanup = mock(ResumeDataCleanup.class);
        User user = mock(User.class);
        when(encoder.encode("not-a-real-password")).thenReturn("dummy-hash");
        when(users.findByEmail("person@example.com")).thenReturn(Optional.of(user));
        when(user.getId()).thenReturn(9L);
        when(user.getEmail()).thenReturn("person@example.com");
        when(encoder.matches("Password123!", "stored-hash")).thenReturn(true);
        when(user.getPasswordHash()).thenReturn("stored-hash");
        when(jwt.generateAccessToken(user)).thenReturn("access-token");
        when(jwt.generateRefreshToken(user)).thenReturn("refresh-token");
        when(jwt.parse("refresh-token", JwtService.TokenType.REFRESH)).thenReturn(Optional.of(
                new JwtService.ParsedToken(9L, "person@example.com", "jwt-id", Instant.now().plusSeconds(500))));

        AuthService service = new AuthService(users, sessions, encoder, jwt, throttle, resumeDataCleanup);
        var response = service.login(new LoginRequest(" Person@Example.com ", "Password123!"), "192.0.2.1", "test-agent");

        assertThat(response.refreshToken()).isEqualTo("refresh-token");
        var captor = org.mockito.ArgumentCaptor.forClass(RefreshToken.class);
        verify(sessions).save(captor.capture());
        assertThat(captor.getValue().getTokenHash()).hasSize(64).isNotEqualTo("refresh-token");
        assertThat(captor.getValue().getUserId()).isEqualTo(9L);
        assertThat(captor.getValue().getUserAgent()).isEqualTo("test-agent");
        verify(throttle).beginAttempt("192.0.2.1", "person@example.com");
        verify(throttle).recordSuccess("192.0.2.1", "person@example.com");
    }

    @Test
    void wrongPasswordRecordsFailureAndDoesNotCreateSession() {
        UserRepository users = mock(UserRepository.class);
        RefreshTokenRepository sessions = mock(RefreshTokenRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtService jwt = mock(JwtService.class);
        LoginAttemptThrottle throttle = mock(LoginAttemptThrottle.class);
        ResumeDataCleanup resumeDataCleanup = mock(ResumeDataCleanup.class);
        User user = mock(User.class);
        when(encoder.encode("not-a-real-password")).thenReturn("dummy-hash");
        when(users.findByEmail("person@example.com")).thenReturn(Optional.of(user));
        when(user.getPasswordHash()).thenReturn("stored-hash");
        when(encoder.matches("wrong-password", "stored-hash")).thenReturn(false);

        AuthService service = new AuthService(users, sessions, encoder, jwt, throttle, resumeDataCleanup);
        assertThatThrownBy(() -> service.login(new LoginRequest("person@example.com", "wrong-password"), "192.0.2.1", null))
                .isInstanceOf(UnauthorizedException.class).hasMessage("Invalid email or password");
        verify(throttle).beginAttempt("192.0.2.1", "person@example.com");
        org.mockito.Mockito.verifyNoInteractions(sessions);
    }

    @Test
    void reuseRevokesFamilyBeforeReturningUnauthorized() {
        UserRepository users = mock(UserRepository.class);
        RefreshTokenRepository sessions = mock(RefreshTokenRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtService jwt = mock(JwtService.class);
        LoginAttemptThrottle throttle = mock(LoginAttemptThrottle.class);
        ResumeDataCleanup resumeDataCleanup = mock(ResumeDataCleanup.class);
        when(encoder.encode("not-a-real-password")).thenReturn("dummy-hash");
        when(jwt.parse("replayed", JwtService.TokenType.REFRESH)).thenReturn(Optional.of(
                new JwtService.ParsedToken(9L, "person@example.com", "id", Instant.now().plusSeconds(300))));
        RefreshToken revoked = new RefreshToken(9L, "hash", "family-id", Instant.now().plusSeconds(300), null);
        revoked.revoke(Instant.now().minusSeconds(2));
        when(sessions.findByTokenHashForUpdate(any())).thenReturn(Optional.of(revoked));

        AuthService service = new AuthService(users, sessions, encoder, jwt, throttle, resumeDataCleanup);
        assertThatThrownBy(() -> service.refresh(new com.jobtrack.user.dto.RefreshRequest("replayed")))
                .isInstanceOf(RefreshTokenReuseException.class);
        verify(sessions).revokeFamily(org.mockito.ArgumentMatchers.eq("family-id"), any());
    }

    @Test
    void accountDeletionChecksPasswordPurgesResumeFilesAndDeletesUser() {
        UserRepository users = mock(UserRepository.class);
        RefreshTokenRepository sessions = mock(RefreshTokenRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtService jwt = mock(JwtService.class);
        LoginAttemptThrottle throttle = mock(LoginAttemptThrottle.class);
        ResumeDataCleanup resumeDataCleanup = mock(ResumeDataCleanup.class);
        User user = mock(User.class);
        when(encoder.encode("not-a-real-password")).thenReturn("dummy-hash");
        when(users.findByIdForUpdate(9L)).thenReturn(Optional.of(user));
        when(user.getPasswordHash()).thenReturn("stored-hash");
        when(encoder.matches("Password123!", "stored-hash")).thenReturn(true);

        AuthService service = new AuthService(users, sessions, encoder, jwt, throttle, resumeDataCleanup);
        service.deleteAccount(9L, new DeleteAccountRequest("Password123!"));

        verify(resumeDataCleanup).deleteAllForUser(9L);
        verify(users).delete(user);
        verify(users).flush();
    }

    @Test
    void accountDeletionDoesNotPurgeDataWhenPasswordIsWrong() {
        UserRepository users = mock(UserRepository.class);
        RefreshTokenRepository sessions = mock(RefreshTokenRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtService jwt = mock(JwtService.class);
        LoginAttemptThrottle throttle = mock(LoginAttemptThrottle.class);
        ResumeDataCleanup resumeDataCleanup = mock(ResumeDataCleanup.class);
        User user = mock(User.class);
        when(encoder.encode("not-a-real-password")).thenReturn("dummy-hash");
        when(users.findByIdForUpdate(9L)).thenReturn(Optional.of(user));
        when(user.getPasswordHash()).thenReturn("stored-hash");
        when(encoder.matches("wrong", "stored-hash")).thenReturn(false);

        AuthService service = new AuthService(users, sessions, encoder, jwt, throttle, resumeDataCleanup);
        assertThatThrownBy(() -> service.deleteAccount(9L, new DeleteAccountRequest("wrong")))
                .isInstanceOf(UnauthorizedException.class).hasMessage("Invalid email or password");
        org.mockito.Mockito.verifyNoInteractions(resumeDataCleanup);
        org.mockito.Mockito.verify(users, org.mockito.Mockito.never()).delete(any());
    }
}
