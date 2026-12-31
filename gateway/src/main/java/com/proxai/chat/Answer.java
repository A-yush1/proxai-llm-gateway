package com.proxai.chat;

/**
 * An answer and where it came from: "ok" for the provider, "exact_hit" for an equal question in the cache,
 * "semantic_hit" for a question with the same meaning, and "merged" when an equal request was already asking and we
 * waited for its answer. The provider is null unless one has just answered.
 */
public record Answer(String status, ChatResponse response, String provider) {

    public Answer(String status, ChatResponse response) {
        this(status, response, null);
    }

    /** True when this request did not need a provider call of its own. */
    public boolean reused() {
        return status.endsWith("_hit") || status.equals("merged");
    }
}
