package com.proxai.cache;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.proxai.TestRedis;
import com.proxai.chat.ChatMessage;
import com.proxai.chat.ChatRequest;
import com.proxai.chat.ChatResponse;

import tools.jackson.databind.json.JsonMapper;

/** Uses a real, temporary Redis, which is emptied before every test. */
class ExactCacheTest {

    private static final StringRedisTemplate redis = TestRedis.connect();

    private final ExactCache cache = new ExactCache(redis, new JsonMapper());
    private final ChatMessage question = new ChatMessage("user", "What is Java?");
    private final ChatRequest request = new ChatRequest("m", List.of(question), 0.5, 100, false);
    private final ChatResponse response = new ChatResponse("1", "chat.completion", "m",
            List.of(new ChatResponse.Choice(0, new ChatMessage("assistant", "A language."), "stop")),
            new ChatResponse.Usage(3, 2, 5));

    @BeforeEach
    void emptyRedis() {
        redis.delete(redis.keys("*"));
    }

    @Test
    void findsASavedAnswer() {
        assertEquals(Optional.empty(), cache.find(1, request));

        save();

        assertEquals(Optional.of(response), cache.find(1, request));
    }

    @Test
    void treatsEveryDifferenceAsAnotherRequest() {
        save();
        var translator = new ChatMessage("system", "Answer in French");

        assertMiss(new ChatRequest("other", List.of(question), 0.5, 100, false));
        assertMiss(new ChatRequest("m", List.of(translator, question), 0.5, 100, false));
        assertMiss(new ChatRequest("m", List.of(question), 0.6, 100, false));
        assertMiss(new ChatRequest("m", List.of(question), 0.5, null, false));
        assertEquals(Optional.empty(), cache.find(2, request));
    }

    @Test
    void sharesAnAnswerBetweenStreamedAndNormalRequests() {
        save();

        assertEquals(Optional.of(response), cache.find(1, new ChatRequest("m", List.of(question), 0.5, 100, true)));
    }

    @Test
    void keepsTheQuestionOutOfTheHash() {
        assertTrue(cache.hash(request).matches("[0-9a-f]{64}"), cache.hash(request));
    }

    @Test
    void ignoresAnEntryItCannotRead() {
        redis.opsForValue().set(redisKey(), "{\"written by\": \"an older version\"");

        assertMiss(request);
    }

    @Test
    void worksWithoutRedis() {
        var broken = new ExactCache(TestRedis.notAvailable(), new JsonMapper());

        assertEquals(Optional.empty(), broken.find(1, request));
    }

    private void assertMiss(ChatRequest other) {
        assertEquals(Optional.empty(), cache.find(1, other));
    }

    /** What the AI service does. */
    private void save() {
        redis.opsForValue().set(redisKey(), new JsonMapper().writeValueAsString(response));
    }

    private String redisKey() {
        return "project:1:exact:" + cache.hash(request);
    }
}
