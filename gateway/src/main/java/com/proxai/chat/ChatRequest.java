package com.proxai.chat;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatRequest(
        @NotBlank(message = "model is required")
        String model,

        @NotEmpty(message = "messages must not be empty")
        List<@Valid ChatMessage> messages,

        @DecimalMin(value = "0.0", message = "temperature must be between 0 and 2")
        @DecimalMax(value = "2.0", message = "temperature must be between 0 and 2")
        Double temperature,

        @JsonProperty("max_tokens")
        @Positive(message = "max_tokens must be greater than 0")
        Integer maxTokens,

        // How the answer is sent does not change the answer. So this is only read, and never becomes part of the hash.
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        Boolean stream) {

    /** Should the answer come piece by piece? */
    public boolean wantsStream() {
        return Boolean.TRUE.equals(stream);  // null when the request does not mention it
    }

    /** The last message. Everything else is the context of the question. */
    public String question() {
        return messages.getLast().content();
    }

    /** The same request without the question. Two questions may share an answer only if their contexts are equal. */
    public ChatRequest context() {
        var others = new ArrayList<>(messages);
        others.set(others.size() - 1, new ChatMessage(messages.getLast().role(), ""));
        return withMessages(others);
    }

    public ChatRequest withModel(String other) {
        return new ChatRequest(other, messages, temperature, maxTokens, stream);
    }

    public ChatRequest withMessages(List<ChatMessage> others) {
        return new ChatRequest(model, others, temperature, maxTokens, stream);
    }
}
