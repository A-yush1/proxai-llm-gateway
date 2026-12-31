package com.proxai.cache;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.proxai.TestRedis;

/** Uses a real, temporary Redis. Every test has its own lock key. */
class RedisLockTest {

    private static final StringRedisTemplate redis = TestRedis.connect();

    private final RedisLock lock = new RedisLock(redis, 35);

    @Test
    void givesTheLockToOnlyOneOfMany() {
        var owners = new AtomicInteger();

        try (var threads = Executors.newFixedThreadPool(50)) {
            for (int i = 0; i < 50; i++) {
                String owner = "request " + i;
                threads.submit(() -> {
                    if (lock.take("many", owner)) {
                        owners.incrementAndGet();
                    }
                });
            }
        }

        assertEquals(1, owners.get());
    }

    @Test
    void canBeTakenAgainAfterRelease() {
        assertTrue(lock.take("again", "first"));
        lock.release("again", "first");

        assertTrue(lock.take("again", "second"));
    }

    @Test
    void neverReleasesTheLockOfAnotherRequest() {
        lock.take("foreign", "first");
        lock.release("foreign", "second");

        assertFalse(lock.take("foreign", "third"));
    }

    @Test
    void waitsUntilTheOwnerIsFinished() {
        lock.take("wait", "first");
        CompletableFuture.runAsync(() -> {
            sleep(400);
            lock.release("wait", "first");
        });

        long waited = millisecondsOf(() -> lock.waitUntilFree("wait"));

        assertTrue(waited >= 300 && waited < 2000, "waited: " + waited);
    }

    @Test
    void expiresWhenTheOwnerCrashes() {
        var shortLock = new RedisLock(redis, 1);
        shortLock.take("crash", "first");  // and never release it

        long waited = millisecondsOf(() -> shortLock.waitUntilFree("crash"));

        assertTrue(waited >= 900 && waited < 2000, "waited: " + waited);
        assertTrue(shortLock.take("crash", "second"));
    }

    @Test
    void letsEverybodyThroughWhenRedisIsDown() {
        var broken = new RedisLock(TestRedis.notAvailable(), 35);

        assertTrue(broken.take("down", "first"));
        assertTrue(broken.take("down", "second"));
        assertDoesNotThrow(() -> broken.waitUntilFree("down"));
        assertDoesNotThrow(() -> broken.release("down", "first"));
    }

    private long millisecondsOf(Runnable work) {
        long start = System.nanoTime();
        work.run();
        return (System.nanoTime() - start) / 1_000_000;
    }

    private void sleep(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
