package com.proxai.provider;

import java.util.List;

import org.springframework.web.client.RestClientException;

import com.proxai.chat.ChatMessage;
import com.proxai.chat.ChatResponse;

/** What has arrived so far. It passes every new piece on at once. */
class PartialAnswer {

    private final AnswerReader reader;
    private final StringBuilder text = new StringBuilder();
    private String finishReason;  // stays null when the provider stops in the middle
    private Integer inputTokens;
    private Integer outputTokens;

    PartialAnswer(AnswerReader reader) {
        this.reader = reader;
    }

    void add(String piece) {
        if (!piece.isEmpty()) {
            text.append(piece);
            reader.read(piece);
        }
    }

    void setFinishReason(String finishReason) {
        this.finishReason = finishReason;
    }

    void setInputTokens(int inputTokens) {
        this.inputTokens = inputTokens;
    }

    void setOutputTokens(int outputTokens) {
        this.outputTokens = outputTokens;
    }

    ChatResponse toResponse(String model) {
        if (finishReason == null || text.toString().isBlank()) {
            throw new RestClientException("The answer is empty or stops in the middle");
        }
        var choice = new ChatResponse.Choice(0, new ChatMessage("assistant", text.toString()), finishReason);
        ChatResponse.Usage usage = inputTokens == null || outputTokens == null ? null
                : new ChatResponse.Usage(inputTokens, outputTokens, inputTokens + outputTokens);
        return new ChatResponse(null, "chat.completion", model, List.of(choice), usage);
    }
}
