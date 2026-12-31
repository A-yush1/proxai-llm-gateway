package com.proxai.limit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.proxai.TestRedis;
import com.proxai.security.Caller;
import com.proxai.security.Role;

/** Runs the Lua script in a real, temporary Redis. Every test uses its own API key. */
class RateLimiterTest {

    private static final StringRedisTemplate redis = TestRedis.connect();

    @Test
    void stopsAtTheLimitAndSaysHowLongToWait() {
        var limiter = new RateLimiter(redis, 2, 60);
        var key = key(1);

        assertEquals("ok", ask(limiter, key));
        assertEquals("ok", ask(limiter, key));
        var third = limiter.check(key, UUID.randomUUID());

        assertEquals("limited", third.result());
        assertTrue(third.waitSeconds() >= 59 && third.waitSeconds() <= 60, "wait: " + third.waitSeconds());
        assertEquals(2, limiter.status(key).used());
    }

    @Test
    void countsEveryKeyAlone() {
        var limiter = new RateLimiter(redis, 1, 60);

        assertEquals("ok", ask(limiter, key(2)));
        assertEquals("ok", ask(limiter, key(3)));
        assertEquals("limited", ask(limiter, key(2)));
    }

    @Test
    void givesBackOnePlaceWhenOneRequestLeavesTheWindow() throws InterruptedException {
        var limiter = new RateLimiter(redis, 2, 1);
        var key = key(4);

        assertEquals("ok", ask(limiter, key));
        Thread.sleep(600);
        assertEquals("ok", ask(limiter, key));
        assertEquals("limited", ask(limiter, key));

        Thread.sleep(500);  // the first request is now older than one second, the second is not
        assertEquals("ok", ask(limiter, key));
        assertEquals("limited", ask(limiter, key));
    }

    @Test
    void neverAllowsMoreThanTheLimitWhenManyAskAtOnce() {
        var limiter = new RateLimiter(redis, 10, 60);
        var key = key(5);
        var allowed = new AtomicInteger();

        try (var threads = Executors.newFixedThreadPool(50)) {
            for (int i = 0; i < 200; i++) {
                threads.submit(() -> {
                    if (ask(limiter, key).equals("ok")) {
                        allowed.incrementAndGet();
                    }
                });
            }
        }

        assertEquals(10, allowed.get());
    }

    @Test
    void letsRequestsThroughWhenRedisIsDown() {
        var limiter = new RateLimiter(TestRedis.notAvailable(), 1, 60);
        var key = key(6);

        assertEquals("skipped", ask(limiter, key));
        assertNull(limiter.status(key).used());
    }

    private Caller key(long id) {
        return new Caller(1, Role.APP, "key:" + id, "website");
    }

    private String ask(RateLimiter limiter, Caller key) {
        return limiter.check(key, UUID.randomUUID()).result();
    }
}
