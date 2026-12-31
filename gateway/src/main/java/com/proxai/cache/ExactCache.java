package com.proxai.cache;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.proxai.chat.ChatRequest;
import com.proxai.chat.ChatResponse;
import com.proxai.common.Sha256;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Finds answers to requests we have seen before. The AI service saves them, because it masks personal data first. */
@Component
public class ExactCache {

    private static final Logger log = LoggerFactory.getLogger(ExactCache.class);

    private final StringRedisTemplate redis;
    private final JsonMapper json;

    public ExactCache(StringRedisTemplate redis, JsonMapper json) {
        this.redis = redis;
        this.json = json;
    }

    public Optional<ChatResponse> find(long projectId, ChatRequest request) {
        try {
            // The project id keeps the answers of different customers apart. cache.py writes the same key.
            String saved = redis.opsForValue().get("project:" + projectId + ":exact:" + hash(request));
            return Optional.ofNullable(saved).map(text -> json.readValue(text, ChatResponse.class));
        } catch (DataAccessException | JacksonException e) {
            // Redis is down, or an older version of the gateway wrote this entry. Then we simply ask the provider.
            log.warn("Could not read the cache: {}", e.getMessage());
            return Optional.empty();
        }
    }

    /** Covers the whole request: model, all messages and every setting. Only equal requests have an equal hash. */
    public String hash(ChatRequest request) {
        return Sha256.hash(json.writeValueAsString(request));
    }
}
