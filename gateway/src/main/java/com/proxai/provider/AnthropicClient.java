package com.proxai.provider;

import static java.util.stream.Collectors.joining;

import java.util.HashMap;
import java.util.Map;

import org.springframework.web.client.RestClient;

import com.proxai.chat.ChatMessage;
import com.proxai.chat.ChatRequest;
import com.proxai.chat.ChatResponse;

import tools.jackson.databind.JsonNode;

/** Translates our request into Anthropic's format, and Anthropic's events into our answer. */
public class AnthropicClient implements ProviderClient {

    private static final int DEFAULT_MAX_TOKENS = 4096;  // Anthropic insists on a limit

    private final RestClient http;
    private final String key;

    public AnthropicClient(RestClient http, String key) {
        this.http = http;
        this.key = key;
    }

    @Override
    public ChatResponse ask(ChatRequest request, AnswerReader reader) {
        var answer = new PartialAnswer(reader);
        EventStream.read(
                http.post().uri("/v1/messages")
                        .header("x-api-key", key)
                        .header("anthropic-version", "2026-10-21")
                        .body(translate(request)),
                event -> add(event, answer));
        return answer.toResponse(request.model());
    }

    /** The system message is a field of its own here. There is no temperature: Anthropic refuses requests with one. */
    private Map<String, Object> translate(ChatRequest request) {
        Map<String, Object> body = new HashMap<>();
        body.put("model", request.model());
        body.put("stream", true);
        body.put("max_tokens", request.maxTokens() == null ? DEFAULT_MAX_TOKENS : request.maxTokens());
        body.put("messages", request.messages().stream().filter(message -> !isSystem(message)).toList());
        String system = request.messages().stream().filter(this::isSystem).map(ChatMessage::content).collect(joining("\n"));
        if (!system.isEmpty()) {
            body.put("system", system);
        }
        return body;
    }

    /** Every event names its type. We need three of them and ignore the others, as Anthropic asks us to. */
    private void add(JsonNode event, PartialAnswer answer) {
        switch (event.path("type").asString("")) {
            case "message_start" ->
                    answer.setInputTokens(event.path("message").path("usage").path("input_tokens").asInt());
            case "content_block_delta" ->
                    answer.add(event.path("delta").path("text").asString(""));  // the model's thoughts have no "text"
            case "message_delta" -> {
                boolean cutOff = event.path("delta").path("stop_reason").asString("").equals("max_tokens");
                answer.setFinishReason(cutOff ? "length" : "stop");
                answer.setOutputTokens(event.path("usage").path("output_tokens").asInt());
            }
            default -> {
            }
        }
    }

    private boolean isSystem(ChatMessage message) {
        return message.role().equals("system");
    }
}
