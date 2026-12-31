package com.proxai.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.proxai.chat.ChatMessage;
import com.proxai.chat.ChatResponse;
import com.sun.net.httpserver.HttpServer;

/** Talks to a tiny web server that plays the AI service, so real HTTP is tested. */
class AiServiceTest {

    private final List<ChatMessage> messages = List.of(new ChatMessage("user", "I am riya@mail.com"));
    private final ChatResponse response = new ChatResponse("1", "chat.completion", "m", List.of(), null);

    private HttpServer server;
    private AiService ai;
    private String received;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.start();
        ai = new AiService("http://localhost:" + server.getAddress().getPort(), 1);
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void returnsTheMaskedMessages() {
        reply("/mask", 200, """
                {"messages": [{"role": "user", "content": "I am [EMAIL]"}], "hidden": ["[EMAIL]"]}""");

        var masked = ai.mask(messages);

        assertEquals("I am [EMAIL]", masked.messages().getFirst().content());
        assertEquals(List.of("[EMAIL]"), masked.hidden());
    }

    @Test
    void refusesWhenItCannotMask() {
        reply("/mask", 500, "{}");
        assertThrows(AiServiceUnavailableException.class, () -> ai.mask(messages));

        server.stop(0);
        assertThrows(AiServiceUnavailableException.class, () -> ai.mask(messages));
    }

    @Test
    void doesNotWaitForeverForASlowService() {
        server.createContext("/mask", exchange -> { });  // never answers

        assertTimeoutPreemptively(Duration.ofSeconds(3),
                () -> assertThrows(AiServiceUnavailableException.class, () -> ai.mask(messages)));
    }

    @Test
    void saysWhetherTheAnswerWasSaved() {
        reply("/save", 200, "null");
        assertTrue(ai.save(7, "abc", "context", "Hi", response));
        assertTrue(received.contains("\"project_id\":7") && received.contains("\"request_hash\":\"abc\""), received);

        server.stop(0);
        assertFalse(ai.save(7, "abc", "context", "Hi", response));
    }

    @Test
    void returnsTheAnswerOfASimilarQuestion() {
        reply("/search", 200, """
                {"similarity": 0.93, "response": {"id": "1", "choices": []}}""");

        var nearest = ai.findSimilar(7, "context", "Hi there");

        assertEquals(0.93, nearest.similarity());
        assertEquals("1", nearest.response().id());
    }

    @Test
    void treatsAFailedSearchAsAMiss() {
        reply("/search", 500, "{}");
        assertNull(ai.findSimilar(7, "context", "Hi").response());

        server.stop(0);
        assertNull(ai.findSimilar(7, "context", "Hi").response());
    }

    @Test
    void comparesTwoQuestions() {
        reply("/compare", 200, """
                {"similarity": 0.3, "zone": "low", "score": null, "same": false, "limits": {"low": 0.45}}""");

        assertEquals(new AiService.Comparison(0.3, "low", null, false, Map.of("low", 0.45)), ai.compare("Hi", "Bye"));
    }

    @Test
    void listsTheSavedQuestions() {
        reply("/projects/7/entries", 200, """
                [{"question": "Hi", "answer": "Hello!", "saved_at": 1767225600.5}]""");

        var entry = new AiService.Entry("Hi", "Hello!", Instant.parse("2026-01-01T00:00:00.500Z"));
        assertEquals(List.of(entry), ai.entries(7));
    }

    private void reply(String path, int status, String body) {
        server.createContext(path, exchange -> {
            received = new String(exchange.getRequestBody().readAllBytes());
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length());
            exchange.getResponseBody().write(body.getBytes());
            exchange.close();
        });
    }
}
