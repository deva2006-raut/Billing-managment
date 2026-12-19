package com.smartbiz.core.auth;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitStoreTest {

    @Test
    void tryAcquireIsAtomicAndEnforcesTheLimit() throws Exception {
        InMemoryRateLimitStore store = new InMemoryRateLimitStore();
        long now = 1_000_000L;
        int threads = 32;
        int maxAttempts = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger allowed = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    start.await();
                    if (store.tryAcquire("register:ip:198.51.100.10", maxAttempts, 60_000L, now).allowed()) {
                        allowed.incrementAndGet();
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        executor.shutdownNow();

        assertThat(allowed.get()).isEqualTo(maxAttempts);
        assertThat(store.retryAfterSeconds("register:ip:198.51.100.10", maxAttempts, now)).isGreaterThan(0L);
        assertThat(store.tryAcquire("register:ip:198.51.100.10", maxAttempts, 60_000L, now).allowed()).isFalse();

        // The fixed window expires and allows a new acquisition.
        RateLimitStore.AcquireResult afterExpiry = store.tryAcquire(
                "register:ip:198.51.100.10",
                maxAttempts,
                60_000L,
                now + 60_001L
        );
        assertThat(afterExpiry.allowed()).isTrue();
        assertThat(store.retryAfterSeconds("register:ip:198.51.100.10", maxAttempts, now + 60_001L)).isZero();
    }

    @Test
    void incrementIsAtomicAndSetsExpiry() throws Exception {
        InMemoryRateLimitStore store = new InMemoryRateLimitStore();
        long now = 2_000_000L;
        int threads = 24;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        Set<Long> counts = ConcurrentHashMap.newKeySet();

        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    start.await();
                    counts.add(store.increment("login:ip:198.51.100.20", 10_000L, now));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        executor.shutdownNow();

        assertThat(counts).containsExactlyInAnyOrderElementsOf(
                IntStream.rangeClosed(1, threads).mapToObj(Long::valueOf).toList()
        );
        assertThat(store.retryAfterSeconds("login:ip:198.51.100.20", threads, now)).isEqualTo(10L);
        assertThat(store.retryAfterSeconds("login:ip:198.51.100.20", threads + 1, now)).isZero();

        // The next increment after expiry starts a fresh window.
        assertThat(store.increment("login:ip:198.51.100.20", 10_000L, now + 10_001L)).isEqualTo(1L);
        assertThat(store.retryAfterSeconds("login:ip:198.51.100.20", 1, now + 10_001L)).isEqualTo(10L);
    }

    @Test
    void resetClearsTheCounter() {
        InMemoryRateLimitStore store = new InMemoryRateLimitStore();
        long now = 3_000_000L;
        store.increment("login:account:198.51.100.30:hash", 60_000L, now);
        assertThat(store.retryAfterSeconds("login:account:198.51.100.30:hash", 1, now)).isGreaterThan(0L);

        store.reset("login:account:198.51.100.30:hash");

        assertThat(store.retryAfterSeconds("login:account:198.51.100.30:hash", 1, now)).isZero();
        assertThat(store.tryAcquire("login:account:198.51.100.30:hash", 1, 60_000L, now).allowed()).isTrue();
    }

    @Test
    void retryAfterRoundsUpRemainingWindow() {
        InMemoryRateLimitStore store = new InMemoryRateLimitStore();
        long now = 4_000_000L;
        store.increment("login:ip:198.51.100.40", 1_000L, now);

        assertThat(store.retryAfterSeconds("login:ip:198.51.100.40", 1, now + 1L)).isEqualTo(1L);
        assertThat(store.retryAfterSeconds("login:ip:198.51.100.40", 1, now + 999L)).isEqualTo(1L);
        assertThat(store.retryAfterSeconds("login:ip:198.51.100.40", 1, now + 1_000L)).isZero();
        assertThat(store.tryAcquire("login:ip:198.51.100.40", 1, 1_000L, now + 1_000L).allowed()).isTrue();
    }
}
