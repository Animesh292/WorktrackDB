package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.exceptionhandler.TooManyLoginAttemptsException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class LoginAttemptLimiterTest {
    private Instant now = Instant.parse("2027-01-01T00:00:00Z");
    private final Clock clock = new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    };
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(3, Duration.ofMinutes(15), clock);

    private void attempts(String email, int n) {
        for (int i = 0; i < n; i++) {
            limiter.registerAttempt(email);
        }
    }

    @Test
    void blocksAfterTheLimitUntilTheWindowEnds() {
        attempts("a@example.com", 3);
        now = now.plus(Duration.ofMinutes(5));
        TooManyLoginAttemptsException e = assertThrows(TooManyLoginAttemptsException.class, () -> limiter.registerAttempt("a@example.com"));
        assertEquals(600, e.getRetryAfterSeconds());
        now = now.plus(Duration.ofMinutes(10));
        assertDoesNotThrow(() -> limiter.registerAttempt("a@example.com"));
    }

    @Test
    void countsPerAccountRegardlessOfCase() {
        attempts("a@example.com", 3);
        assertThrows(TooManyLoginAttemptsException.class, () -> limiter.registerAttempt("A@Example.com"));
        assertDoesNotThrow(() -> limiter.registerAttempt("b@example.com"));
    }

    @Test
    void successfulLoginClearsTheCount() {
        attempts("a@example.com", 2);
        limiter.reset("A@example.com");
        assertDoesNotThrow(() -> attempts("a@example.com", 3));
    }

    @Test
    void invalidSettingsAreRejectedAtStartup() {
        assertThrows(IllegalArgumentException.class, () -> new LoginAttemptLimiter(0, Duration.ofMinutes(1), clock));
        assertThrows(IllegalArgumentException.class, () -> new LoginAttemptLimiter(1, Duration.ZERO, clock));
    }
}
