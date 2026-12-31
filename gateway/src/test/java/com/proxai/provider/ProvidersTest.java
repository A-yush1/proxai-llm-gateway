package com.proxai.provider;

import static com.proxai.provider.AnswerReader.NOBODY;
import static com.proxai.provider.PretendedProvider.COMPLETE_ANSWER;
import static com.proxai.provider.PretendedProvider.DOWN;
import static com.proxai.provider.PretendedProvider.FIRST_PIECE;
import static com.proxai.provider.PretendedProvider.OPENAI_ANSWER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.proxai.TestRedis;
import com.proxai.chat.ChatMessage;
import com.proxai.chat.ChatRequest;
import com.proxai.chat.UserLeftException;
import com.proxai.provider.PretendedProvider.Reply;
import com.proxai.usage.Journey;

/** Two pretended providers, "A" and "B", and a real, temporary Redis for the circuit breaker. */
class ProvidersTest {

    private static final StringRedisTemplate redis = TestRedis.connect();
    private final CircuitBreaker breaker = new CircuitBreaker(redis, 2, 60);
    private final ChatRequest request = new ChatRequest("small", List.of(new ChatMessage("user", "Hi")), null, null, false);
    private final Journey journey = new Journey();

    @BeforeEach
    void closeBreakers() {
        redis.delete(redis.keys("breaker:*"));
    }

    @Test
    void asksTheFirstProviderByItsOwnModelName() throws IOException {
        try (var a = new PretendedProvider(OPENAI_ANSWER); var b = new PretendedProvider(OPENAI_ANSWER)) {
            Providers.Result result = providers(a, b).ask(request, journey, NOBODY);

            assertEquals("A", result.provider());
            assertEquals("real-name", result.response().model());
            assertEquals(List.of("A ok"), steps());
            assertEquals(0, b.requests.size());
        }
    }

    @Test
    void triesAgainAfterAShortGlitch() throws IOException {
        try (var a = new PretendedProvider(DOWN, OPENAI_ANSWER); var b = new PretendedProvider(OPENAI_ANSWER)) {
            breaker.recordFailure("A");

            assertEquals("A", providers(a, b).ask(request, journey, NOBODY).provider());
            assertEquals(List.of("A failed", "A again ok"), steps());
            assertEquals(0, breaker.status("A").failures());  // the success has ended the row of failures
        }
    }

    @Test
    void asksTheNextProviderAfterTwoFailures() throws IOException {
        try (var a = new PretendedProvider(DOWN); var b = new PretendedProvider(OPENAI_ANSWER)) {
            assertEquals("B", providers(a, b).ask(request, journey, NOBODY).provider());
            assertEquals(List.of("A failed", "A again failed", "B ok"), steps());
            assertEquals(1, breaker.status("A").failures());
        }
    }

    @Test
    void doesNotWaitTwiceForASlowProvider() throws IOException {
        try (var a = new PretendedProvider(new Reply(200, "{}", 5000)); var b = new PretendedProvider(OPENAI_ANSWER)) {
            assertEquals("B", providers(a, b).ask(request, journey, NOBODY).provider());
            assertEquals(List.of("A failed", "B ok"), steps());
            assertTrue(journey.steps().getFirst().ms() < 4000);  // the limit is 3 seconds, also when the headers came in time
        }
    }

    @Test
    void skipsAProviderThatKeepsFailing() throws IOException {
        try (var a = new PretendedProvider(DOWN); var b = new PretendedProvider(OPENAI_ANSWER)) {
            Providers providers = providers(a, b);
            providers.ask(request, new Journey(), NOBODY);
            providers.ask(request, new Journey(), NOBODY);
            providers.ask(request, journey, NOBODY);

            assertEquals(List.of("A skipped", "B ok"), steps());
            assertEquals(4, a.requests.size());  // two requests, each tried twice
        }
    }

    @Test
    void doesNotBlameTheProviderForAWrongRequest() throws IOException {
        try (var a = new PretendedProvider(new Reply(400, "{}", 0)); var b = new PretendedProvider(OPENAI_ANSWER)) {
            assertThrows(ProviderRejectedException.class, () -> providers(a, b).ask(request, journey, NOBODY));

            assertEquals(1, a.requests.size());
            assertEquals(0, b.requests.size());
            assertEquals(0, breaker.status("A").failures());
        }
    }

    @Test
    void doesNotAcceptAReplyWithoutAnAnswer() throws IOException {
        String emptyAnswer = "data: {\"choices\": [{\"delta\": {\"content\": \"\"}, \"finish_reason\": \"stop\"}]}";
        String errorEvent = "data: {\"error\": {\"message\": \"overloaded\"}}";
        for (String body : List.of("", "<html>", "data: <html>", "data: {}", emptyAnswer, errorEvent, FIRST_PIECE)) {
            try (var a = new PretendedProvider(new Reply(200, body, 0)); var b = new PretendedProvider(OPENAI_ANSWER)) {
                redis.delete(redis.keys("breaker:*"));
                assertEquals("B", providers(a, b).ask(request, new Journey(), NOBODY).provider(), "body: " + body);
            }
        }
    }

    @Test
    void nobodyTakesOverAfterTheFirstPiece() throws IOException {
        try (var a = new PretendedProvider(new Reply(200, FIRST_PIECE, 0)); var b = new PretendedProvider(OPENAI_ANSWER)) {
            var pieces = new Pieces();
            assertThrows(AnswerBrokeOffException.class, () -> providers(a, b).ask(request, journey, pieces));

            assertEquals(List.of("Hel"), pieces.all);
            assertEquals(List.of("A failed"), steps());
            assertEquals(0, b.requests.size());
            assertEquals(1, breaker.status("A").failures());
        }
    }

    @Test
    void takesOverUnnoticedWhenTheUserHasReadNothing() throws IOException {
        try (var a = new PretendedProvider(DOWN); var b = new PretendedProvider(OPENAI_ANSWER)) {
            var pieces = new Pieces();
            providers(a, b).ask(request, journey, pieces);

            assertEquals(List.of("Hel", "lo!"), pieces.all);
        }
    }

    @Test
    void waitsForALongAnswerAsLongAsPiecesArrive() throws IOException {
        try (var a = new PretendedProvider(new Reply(200, COMPLETE_ANSWER, 900)); var b = new PretendedProvider(DOWN)) {
            providers(a, b).ask(request, journey, NOBODY);

            assertEquals(List.of("A ok"), steps());  // 5 events and 4.5 seconds, but never 3 seconds without an event
        }
    }

    @Test
    void hangsUpWhenTheUserLeaves() throws Exception {
        var longAnswer = new Reply(200, FIRST_PIECE.repeat(100), 100);
        try (var a = new PretendedProvider(longAnswer); var b = new PretendedProvider(OPENAI_ANSWER)) {
            var reader = new Pieces() {
                @Override
                public void read(String piece) {
                    throw new UserLeftException(null);
                }
            };
            assertThrows(UserLeftException.class, () -> providers(a, b).ask(request, journey, reader));

            assertTrue(a.callerLeft.await(2, TimeUnit.SECONDS));  // the whole answer would take 10 seconds
            assertEquals(List.of("A stopped"), steps());
            assertEquals(0, breaker.status("A").failures());
        }
    }

    @Test
    void saysSoWhenNobodyAnswers() throws IOException {
        try (var a = new PretendedProvider(DOWN); var b = new PretendedProvider(DOWN)) {
            Providers providers = providers(a, b);

            for (int i = 0; i < 3; i++) {  // the third time both are skipped
                assertThrows(ProviderUnavailableException.class, () -> providers.ask(request, new Journey(), NOBODY));
            }
            assertEquals(4, a.requests.size());
        }
    }

    @Test
    void namesTheModelsItKnows() throws IOException {
        try (var a = new PretendedProvider(OPENAI_ANSWER)) {
            var error = assertThrows(UnknownModelException.class, () -> providers(a, a).checkModel("huge"));
            assertEquals("Unknown model 'huge'. Use one of these: small", error.getMessage());
        }
    }

    /** They wait 3 seconds for an answer. */
    private Providers providers(PretendedProvider a, PretendedProvider b) {
        return new Providers(new ProviderSettings(3, List.of(a.settings("A"), b.settings("B"))), breaker);
    }

    private List<String> steps() {
        return journey.steps().stream().map(step -> step.name() + " " + step.result()).toList();
    }
}
