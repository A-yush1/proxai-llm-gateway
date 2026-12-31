package com.proxai.limit;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import com.proxai.security.Caller;

import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** Allows each API key and each person a number of requests per time window. The counting happens in sliding-window.lua. */
@Component
public class RateLimiter {

    /** The result is "ok", "limited" or "skipped". */
    public record Decision(String result, long waitSeconds) {
    }

    /** What the dashboard shows. Used is null when Redis is not available. */
    @JsonNaming(SnakeCaseStrategy.class)
    public record Status(int limit, int windowSeconds, Long used) {
    }

    private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);
    private static final RedisScript<Long> SLIDING_WINDOW =
            RedisScript.of(new ClassPathResource("sliding-window.lua"), Long.class);

    private final StringRedisTemplate redis;
    private final int limit;
    private final int windowSeconds;

    public RateLimiter(StringRedisTemplate redis,
                       @Value("${rate-limit.requests}") int limit,
                       @Value("${rate-limit.window-seconds}") int windowSeconds) {
        this.redis = redis;
        this.limit = limit;
        this.windowSeconds = windowSeconds;
    }

    public Decision check(Caller caller, UUID requestId) {
        try {
            long waitMs = redis.execute(SLIDING_WINDOW, List.of(redisKey(caller)),
                    String.valueOf(windowSeconds * 1000), String.valueOf(limit), requestId.toString());
            if (waitMs == 0) {
                return new Decision("ok", 0);
            }
            return new Decision("limited", Math.ceilDiv(waitMs, 1000));
        } catch (DataAccessException e) {
            // The limit protects our budget, not our secrets, so without Redis it is better to answer than to refuse.
            log.warn("Rate limit skipped, Redis is not available: {}", e.getMessage());
            return new Decision("skipped", 0);
        }
    }

    public Status status(Caller caller) {
        try {
            long windowStart = System.currentTimeMillis() - windowSeconds * 1000L;
            Long used = redis.opsForZSet().count(redisKey(caller), windowStart, Double.MAX_VALUE);
            return new Status(limit, windowSeconds, used);
        } catch (DataAccessException e) {
            return new Status(limit, windowSeconds, null);
        }
    }

    private String redisKey(Caller caller) {
        return "project:" + caller.projectId() + ":rate:" + caller.name();
    }
}
