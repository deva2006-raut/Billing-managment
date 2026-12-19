package com.smartbiz.core.auth;

/**
 * Fixed-window counter storage for auth rate limiting.
 * Implementations must make each check/increment atomic per key and expire counters after the window.
 */
public interface RateLimitStore {

    record AcquireResult(boolean allowed, long retryAfterSeconds) {
    }

    AcquireResult tryAcquire(String key, int maxAttempts, long windowMillis, long nowMillis);

    long increment(String key, long windowMillis, long nowMillis);

    long retryAfterSeconds(String key, int maxAttempts, long nowMillis);

    void reset(String key);
}
