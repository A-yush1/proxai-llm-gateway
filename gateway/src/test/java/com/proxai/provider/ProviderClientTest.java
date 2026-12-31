package com.proxai.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.proxai.chat.ChatMessage;
import com.proxai.chat.ChatRequest;
import com.proxai.chat.ChatResponse;
import com.proxai.common.Http;
import com.proxai.provider.PretendedProvider.Reply;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** What do the two clients send, and what do they make of the events that come back? */
class ProviderClientTest {

    private final ChatRequest request = new ChatRequest("m",
            List.of(new ChatMessage("system", "Be short."), new ChatMessage("user", "Hi")), 0.5, 20, false);
    private final Pieces pieces = new Pieces();

    @Test
    void talksToOpenAiInItsOwnFormat() throws IOException {
        try (var server = new PretendedProvider(PretendedProvider.OPENAI_ANSWER)) {
            var client = new OpenAiClient(Http.streamingClient(server.url(), 1), "key", "max_completion_tokens");
            ChatResponse response = client.ask(request, pieces);

            assertEquals(List.of("Hel", "lo!"), pieces.all);
            assertEquals("Hello!", response.text());
            assertEquals("stop", response.choices().getFirst().finishReason());
            assertEquals(new ChatResponse.Usage(3, 5, 8), response.usage());

            assertEquals("/chat/completions", pathOf(server));
            assertEquals(2, bodyOf(server).get("messages").size());
            assertEquals(20, bodyOf(server).get("max_completion_tokens").asInt());
            assertFalse(bodyOf(server).has("max_tokens"));
            assertTrue(bodyOf(server).get("stream").asBoolean());
            assertTrue(bodyOf(server).get("stream_options").get("include_usage").asBoolean());
        }
    }

    @Test
    void understandsDeepSeekWhichSendsTheUsageWithTheEnd() throws IOException {
        var reply = new Reply(200, """
                : keep-alive

                data: {"choices": [{"delta": {"role": "assistant", "content": null, "reasoning_content": "Hmm"}, "finish_reason": null}]}

                data: {"choices": [{"delta": {"content": "Hello!"}, "finish_reason": "length"}], "usage": {"prompt_tokens": 7, "completion_tokens": 9}}

                data: [DONE]

                """, 0);
        try (var server = new PretendedProvider(reply)) {
            ChatResponse response = new OpenAiClient(Http.streamingClient(server.url(), 1), "key", "max_tokens").ask(request, pieces);

            assertEquals(List.of("Hello!"), pieces.all);
            assertEquals("length", response.choices().getFirst().finishReason());
            assertEquals(new ChatResponse.Usage(7, 9, 16), response.usage());
        }
    }

    @Test
    void knowsNoCostWhenTheProviderDoesNotCount() throws IOException {
        String body = PretendedProvider.FIRST_PIECE + "data: {\"choices\": [{\"delta\": {}, \"finish_reason\": \"stop\"}]}\n\n";
        try (var server = new PretendedProvider(new Reply(200, body, 0))) {
            assertNull(new OpenAiClient(Http.streamingClient(server.url(), 1), "key", "max_tokens").ask(request, pieces).usage());
        }
    }

    @Test
    void translatesForAnthropicAndBack() throws IOException {
        var reply = new Reply(200, """
                event: message_start
                data: {"type": "message_start", "message": {"id": "msg_1", "usage": {"input_tokens": 7, "output_tokens": 1}}}

                event: content_block_delta
                data: {"type": "content_block_delta", "index": 0, "delta": {"type": "thinking_delta", "thinking": "Hmm"}}

                event: ping
                data: {"type": "ping"}

                event: content_block_delta
                data: {"type": "content_block_delta", "index": 1, "delta": {"type": "text_delta", "text": "Hel"}}

                event: content_block_delta
                data: {"type": "content_block_delta", "index": 1, "delta": {"type": "text_delta", "text": "lo!"}}

                event: message_delta
                data: {"type": "message_delta", "delta": {"stop_reason": "max_tokens"}, "usage": {"output_tokens": 9}}

                event: message_stop
                data: {"type": "message_stop"}

                """, 0);
        try (var server = new PretendedProvider(reply)) {
            ChatResponse response = new AnthropicClient(Http.streamingClient(server.url(), 1), "key").ask(request, pieces);

            assertEquals(List.of("Hel", "lo!"), pieces.all);
            assertEquals("Hello!", response.text());
            assertEquals("length", response.choices().getFirst().finishReason());
            assertEquals(new ChatResponse.Usage(7, 9, 16), response.usage());

            assertEquals("/v1/messages", pathOf(server));
            assertEquals("Be short.", bodyOf(server).get("system").asString());
            assertEquals(1, bodyOf(server).get("messages").size());
            assertEquals(20, bodyOf(server).get("max_tokens").asInt());
            assertTrue(bodyOf(server).get("stream").asBoolean());
            assertFalse(bodyOf(server).has("temperature"));
        }
    }

    private String pathOf(PretendedProvider server) {
        return server.requests.getFirst().split(" ")[0];
    }

    private JsonNode bodyOf(PretendedProvider server) {
        return new JsonMapper().readTree(server.requests.getFirst().split(" ", 2)[1]);
    }
}
