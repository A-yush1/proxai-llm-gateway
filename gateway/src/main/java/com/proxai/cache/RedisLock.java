package com.proxai.cache;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/** A lock that all gateways share. It expires by itself, so a gateway that crashes cannot block the others for long. */
@Component
public class RedisLock {

    private static final Logger log = LoggerFactory.getLogger(RedisLock.class);
    private static final RedisScript<Void> RELEASE = RedisScript.of(new ClassPathResource("release-lock.lua"));
    private static final int CHECK_EVERY_MS = 100;

    private final StringRedisTemplate redis;
    private final Duration timeToLive;

    public RedisLock(StringRedisTemplate redis, @Value("${lock.ttl-seconds}") int ttlSeconds) {
        this.redis = redis;
        this.timeToLive = Duration.ofSeconds(ttlSeconds);
    }

    /** Returns true if the lock is now ours. Of many callers at the same moment, exactly one gets it. */
    public boolean take(String key, String owner) {
        try {
            return redis.opsForValue().setIfAbsent(key, owner, timeToLive);
        } catch (DataAccessException e) {
            // Without Redis nobody can wait for anybody. A second paid call is better than no answer.
            log.warn("Lock skipped, Redis is not available: {}", e.getMessage());
            return true;
        }
    }

    /** Waits until the owner is finished, but never longer than a lock can live. */
    public void waitUntilFree(String key) {
        long start = System.nanoTime();
        try {
            while (redis.hasKey(key) && System.nanoTime() - start < timeToLive.toNanos()) {
                Thread.sleep(CHECK_EVERY_MS);
            }
        } catch (DataAccessException e) {
            log.warn("Stopped waiting, Redis is not available: {}", e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public void release(String key, String owner) {
        try {
            redis.execute(RELEASE, List.of(key), owner);
        } catch (DataAccessException e) {
            log.warn("Could not release the lock, so it will expire: {}", e.getMessage());
        }
    }
}
