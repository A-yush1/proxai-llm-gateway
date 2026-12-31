package com.proxai.provider;

import java.util.HashMap;
import java.util.Map;

import org.springframework.web.client.RestClient;

import com.proxai.chat.ChatRequest;
import com.proxai.chat.ChatResponse;

import tools.jackson.databind.JsonNode;

/** For OpenAI, and for others that use the same format, such as DeepSeek. */
public class OpenAiClient implements ProviderClient {

    private final RestClient http;
    private final String key;
    private final String limitField;

    /** The limit field is the only difference: OpenAI has renamed max_tokens, DeepSeek has not. */
    public OpenAiClient(RestClient http, String key, String limitField) {
        this.http = http;
        this.key = key;
        this.limitField = limitField;
    }

    @Override
    public ChatResponse ask(ChatRequest request, AnswerReader reader) {
        Map<String, Object> body = new HashMap<>();
        body.put("model", request.model());
        body.put("messages", request.messages());
        body.put("stream", true);
        body.put("stream_options", Map.of("include_usage", true));  // otherwise OpenAI does not count the tokens for us
        if (request.temperature() != null) {
            body.put("temperature", request.temperature());
        }
        if (request.maxTokens() != null) {
            body.put(limitField, request.maxTokens());
        }

        var answer = new PartialAnswer(reader);
        EventStream.read(
                http.post().uri("/chat/completions").header("Authorization", "Bearer " + key).body(body),
                event -> add(event, answer));
        return answer.toResponse(request.model());
    }

    /** An event has a piece of the text, the reason for the end, or the number of tokens. path() skips what is missing. */
    private void add(JsonNode event, PartialAnswer answer) {
        JsonNode choice = event.path("choices").path(0);
        answer.add(choice.path("delta").path("content").asString(""));
        if (choice.hasNonNull("finish_reason")) {
            answer.setFinishReason(choice.path("finish_reason").asString());
        }
        if (event.hasNonNull("usage")) {
            answer.setInputTokens(event.path("usage").path("prompt_tokens").asInt());
            answer.setOutputTokens(event.path("usage").path("completion_tokens").asInt());
        }
    }
}
