package com.example.demo.service;

import com.example.demo.service.exception.TooManyAttemptsException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory brute-force guard for the "view on this device" login: {@value #MAX_FAILURES} failed passwords
 * lock that user id for {@link #LOCK_DURATION}. State resets on restart, which is acceptable for a soft lock.
 */
@Component
public class LoginAttemptLimiter {

    static final int MAX_FAILURES = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(5);

    private record Attempt(int failures, Instant lockedUntil) {
    }

    private final ConcurrentHashMap<String, Attempt> attempts = new ConcurrentHashMap<>();

    /** Throws while the user id is locked; call before checking the password. */
    public void assertNotLocked(String userId) {
        Attempt attempt = attempts.get(userId);
        if (attempt != null && attempt.lockedUntil() != null) {
            if (Instant.now().isBefore(attempt.lockedUntil())) {
                throw new TooManyAttemptsException("비밀번호를 여러 번 틀렸습니다. 5분 뒤에 다시 시도해 주세요.");
            }
            attempts.remove(userId);
        }
    }

    public void recordFailure(String userId) {
        attempts.merge(userId, new Attempt(1, null), (old, ignored) -> {
            int failures = old.failures() + 1;
            return new Attempt(failures, failures >= MAX_FAILURES ? Instant.now().plus(LOCK_DURATION) : null);
        });
    }

    public void recordSuccess(String userId) {
        attempts.remove(userId);
    }
}
