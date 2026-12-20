package com.jobtrack.user.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jobtrack.exception.TooManyRequestsException;
import com.jobtrack.security.rate.InMemoryRateLimitStore;
import org.junit.jupiter.api.Test;

class LoginAttemptThrottleTest {

    @Test
    void blocksAtTheConfiguredLimitAndNormalizesEmail() {
        LoginAttemptThrottle throttle = new LoginAttemptThrottle(new LoginThrottleProperties(2, 15), new InMemoryRateLimitStore());
        throttle.beginAttempt("192.0.2.10", "Person@Example.com");
        assertThatCode(() -> throttle.beginAttempt("192.0.2.10", "person@example.com")).doesNotThrowAnyException();
        assertThatThrownBy(() -> throttle.beginAttempt("192.0.2.10", "PERSON@example.com"))
                .isInstanceOf(TooManyRequestsException.class);
        assertThatCode(() -> throttle.beginAttempt("192.0.2.11", "person@example.com")).doesNotThrowAnyException();
    }

    @Test
    void successfulLoginClearsOnlyThatIpAndEmailWindow() {
        LoginAttemptThrottle throttle = new LoginAttemptThrottle(new LoginThrottleProperties(1, 15), new InMemoryRateLimitStore());
        throttle.beginAttempt("192.0.2.10", "person@example.com");
        throttle.recordSuccess("192.0.2.10", "PERSON@example.com");
        assertThatCode(() -> throttle.beginAttempt("192.0.2.10", "person@example.com")).doesNotThrowAnyException();
    }
}
