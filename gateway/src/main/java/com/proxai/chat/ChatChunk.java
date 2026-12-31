package com.proxai.chat;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/** One piece of a streamed answer, in OpenAI's format. Only the last one has a finish reason and the usage. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatChunk(String id, String object, String model, List<Choice> choices, ChatResponse.Usage usage) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Choice(int index, Delta delta, @JsonProperty("finish_reason") String finishReason) {
    }

    /** What is new since the last piece. The role comes once, at the start. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Delta(String role, String content) {
    }
}
