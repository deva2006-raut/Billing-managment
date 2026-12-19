package com.smartbiz.core.auth;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory fixed-window store. Counters are atomic per key and expire after the configured window.
 * This store is per backend instance; a shared store such as Redis is required for multiple replicas.
 */
@Component
public class InMemoryRateLimitStore implements RateLimitStore {

    private static final int CLEANUP_THRESHOLD = 4096;
    private final ConcurrentMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong operationCounter = new AtomicLong();

    @Override
    public AcquireResult tryAcquire(String key, int maxAttempts, long windowMillis, long nowMillis) {
        int effectiveMax = Math.max(1, maxAttempts);
        long effectiveWindow = Math.max(1L, windowMillis);
        AcquireResult[] result = new AcquireResult[1];
        windows.compute(key, (ignored, existing) -> {
            if (existing == null || existing.resetAtMillis <= nowMillis) {
                result[0] = new AcquireResult(true, 0L);
                return new Window(nowMillis + effectiveWindow, 1L);
            }
            if (existing.count >= effectiveMax) {
                result[0] = new AcquireResult(false, retryAfterSeconds(existing, nowMillis));
                return existing;
            }
            existing.count++;
            result[0] = new AcquireResult(true, 0L);
            return existing;
        });
        cleanupIfNeeded(nowMillis);
        return result[0];
    }

    @Override
    public long increment(String key, long windowMillis, long nowMillis) {
        long effectiveWindow = Math.max(1L, windowMillis);
        long[] updatedCount = new long[1];
        windows.compute(key, (ignored, existing) -> {
            if (existing == null || existing.resetAtMillis <= nowMillis) {
                Window created = new Window(nowMillis + effectiveWindow, 1L);
                updatedCount[0] = created.count;
                return created;
            }
            existing.count++;
            updatedCount[0] = existing.count;
            return existing;
        });
        cleanupIfNeeded(nowMillis);
        return updatedCount[0];
    }

    @Override
    public long retryAfterSeconds(String key, int maxAttempts, long nowMillis) {
        Window window = windows.get(key);
        if (window == null || window.resetAtMillis <= nowMillis || window.count < Math.max(1, maxAttempts)) {
            return 0L;
        }
        return retryAfterSeconds(window, nowMillis);
    }

    @Override
    public void reset(String key) {
        windows.remove(key);
    }

    private long retryAfterSeconds(Window window, long nowMillis) {
        return Math.max(1L, (window.resetAtMillis - nowMillis + 999L) / 1000L);
    }

    private void cleanupIfNeeded(long nowMillis) {
        if (windows.size() > CLEANUP_THRESHOLD && (operationCounter.incrementAndGet() & 0xFFL) == 0L) {
            windows.entrySet().removeIf(entry -> entry.getValue().resetAtMillis <= nowMillis);
        }
    }

    private static final class Window {
        private final long resetAtMillis;
        private long count;

        private Window(long resetAtMillis, long count) {
            this.resetAtMillis = resetAtMillis;
            this.count = count;
        }
    }
}
