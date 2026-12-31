package com.proxai.provider;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.proxai.TestRedis;

/** Every test uses its own provider name. The breaker opens after 3 failures, for 1 second. */
class CircuitBreakerTest {

    private static final StringRedisTemplate redis = TestRedis.connect();
    private final CircuitBreaker breaker = new CircuitBreaker(redis, 3, 1);

    @Test
    void opensAfterThreeFailuresForAllGateways() {
        fail("one", 2);
        assertFalse(breaker.isOpen("one"));
        fail("one", 1);

        var otherGateway = new CircuitBreaker(redis, 3, 1);
        assertTrue(otherGateway.isOpen("one"));
        assertFalse(otherGateway.isOpen("another provider"));
        assertEquals("open", breaker.status("one").state());
    }

    @Test
    void countsOnlyFailuresInARow() {
        fail("two", 2);
        breaker.recordSuccess("two");
        fail("two", 2);

        assertFalse(breaker.isOpen("two"));
        assertEquals(new CircuitBreaker.Status("closed", 2, 0), breaker.status("two"));
    }

    @Test
    void afterAPauseOneFailureIsEnoughToOpenItAgain() throws InterruptedException {
        fail("three", 3);
        Thread.sleep(1100);
        assertFalse(breaker.isOpen("three"));
        assertEquals("testing", breaker.status("three").state());

        fail("three", 1);
        assertTrue(breaker.isOpen("three"));
    }

    @Test
    void afterAPauseOneSuccessClosesIt() throws InterruptedException {
        fail("four", 3);
        Thread.sleep(1100);
        breaker.recordSuccess("four");

        assertEquals(new CircuitBreaker.Status("closed", 0, 0), breaker.status("four"));
    }

    @Test
    void countsAsClosedWithoutRedis() {
        var withoutRedis = new CircuitBreaker(TestRedis.notAvailable(), 3, 1);

        assertFalse(withoutRedis.isOpen("five"));
        assertEquals("closed", withoutRedis.status("five").state());
        assertDoesNotThrow(() -> withoutRedis.recordFailure("five"));
        assertDoesNotThrow(() -> withoutRedis.recordSuccess("five"));
    }

    private void fail(String provider, int times) {
        for (int i = 0; i < times; i++) {
            breaker.recordFailure(provider);
        }
    }
}
