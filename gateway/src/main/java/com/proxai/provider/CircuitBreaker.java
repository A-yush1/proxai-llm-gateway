package com.proxai.provider;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Remembers which providers are failing, so that we stop asking them for a while. All gateways share this memory.
 * Without Redis every breaker counts as closed.
 */
@Component
public class CircuitBreaker {

    /** The state is "closed" (all is well), "open" (not asked) or "testing" (the next failure opens it again). */
    public record Status(String state, int failures, @JsonProperty("open_seconds") long openSeconds) {
    }

    private static final Logger log = LoggerFactory.getLogger(CircuitBreaker.class);
    private static final RedisScript<Void> RECORD_FAILURE = RedisScript.of(new ClassPathResource("record-failure.lua"));

    private final StringRedisTemplate redis;
    private final int maxFailures;
    private final int openSeconds;

    public CircuitBreaker(StringRedisTemplate redis, @Value("${breaker.failures}") int maxFailures,
                          @Value("${breaker.open-seconds}") int openSeconds) {
        this.redis = redis;
        this.maxFailures = maxFailures;
        this.openSeconds = openSeconds;
    }

    public boolean isOpen(String provider) {
        try {
            return redis.hasKey(openKey(provider));
        } catch (DataAccessException e) {
            log.warn("Circuit breaker skipped, Redis is not available: {}", e.getMessage());
            return false;
        }
    }

    public void recordFailure(String provider) {
        // The count must live longer than the open time. Then one more failure is enough to open the breaker again.
        int forgetAfterSeconds = 2 * openSeconds;
        try {
            redis.execute(RECORD_FAILURE, List.of(failuresKey(provider), openKey(provider)),
                    String.valueOf(forgetAfterSeconds), String.valueOf(maxFailures), String.valueOf(openSeconds));
        } catch (DataAccessException e) {
            log.warn("Failure not counted, Redis is not available: {}", e.getMessage());
        }
    }

    public void recordSuccess(String provider) {
        try {
            redis.delete(failuresKey(provider));
        } catch (DataAccessException e) {
            log.warn("Success not counted, Redis is not available: {}", e.getMessage());
        }
    }

    /** For the dashboard. */
    public Status status(String provider) {
        try {
            String count = redis.opsForValue().get(failuresKey(provider));
            int failures = count == null ? 0 : Integer.parseInt(count);
            long secondsLeft = redis.getExpire(openKey(provider), TimeUnit.SECONDS);  // below 0 without such a key
            if (secondsLeft >= 0) {
                return new Status("open", failures, secondsLeft);
            }
            return new Status(failures >= maxFailures ? "testing" : "closed", failures, 0);
        } catch (DataAccessException e) {
            return new Status("closed", 0, 0);
        }
    }

    private String failuresKey(String provider) {
        return "breaker:" + provider + ":failures";
    }

    private String openKey(String provider) {
        return "breaker:" + provider + ":open";
    }
}
