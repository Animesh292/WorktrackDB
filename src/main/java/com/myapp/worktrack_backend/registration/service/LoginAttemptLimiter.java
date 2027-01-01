package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.exceptionhandler.TooManyLoginAttemptsException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Limits password attempts per account within a fixed window. A correct password clears the count.
 * Counts are kept in memory: each application instance has its own, and a restart clears them.
 */
@Component
public class LoginAttemptLimiter {
    private static final int MAX_TRACKED_ACCOUNTS = 100_000;

    private record Window(Instant end, int attempts) {
    }

    private final int maxAttempts;
    private final Duration window;
    private final Clock clock;
    /** Insertion order is expiry order, because a new window is always added at the end. */
    private final Map<String, Window> windows = new LinkedHashMap<>();

    @Autowired
    public LoginAttemptLimiter(@Value("${worktrack.login.max-attempts:10}") int maxAttempts,
                               @Value("${worktrack.login.window:PT15M}") Duration window) {
        this(maxAttempts, window, Clock.systemUTC());
    }

    public LoginAttemptLimiter(int maxAttempts, Duration window, Clock clock) {
        if (maxAttempts < 1 || window.isNegative() || window.isZero()) {
            throw new IllegalArgumentException("Login attempt limit and window must be positive");
        }
        this.maxAttempts = maxAttempts;
        this.window = window;
        this.clock = clock;
    }

    /** Called before the password is checked, so that parallel guesses cannot exceed the limit. */
    public synchronized void registerAttempt(String email) {
        Instant now = clock.instant();
        Iterator<Window> oldest = windows.values().iterator();
        while (oldest.hasNext() && !oldest.next().end().isAfter(now)) {
            oldest.remove();
        }
        String key = key(email);
        Window current = windows.get(key);
        if (current == null) {
            if (windows.size() >= MAX_TRACKED_ACCOUNTS) {
                windows.remove(windows.keySet().iterator().next());
            }
            windows.put(key, new Window(now.plus(window), 1));
        } else if (current.attempts() >= maxAttempts) {
            throw new TooManyLoginAttemptsException(Math.max(1, Duration.between(now, current.end()).toSeconds()));
        } else {
            windows.put(key, new Window(current.end(), current.attempts() + 1));
        }
    }

    public synchronized void reset(String email) {
        windows.remove(key(email));
    }

    private static String key(String email) {
        return email.toLowerCase(Locale.ROOT);
    }
}
