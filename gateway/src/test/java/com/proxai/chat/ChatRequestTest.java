package com.proxai.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class ChatRequestTest {

    private final ChatMessage french = new ChatMessage("system", "Answer in French");
    private final ChatMessage hi = new ChatMessage("user", "Hi");
    private final ChatMessage bye = new ChatMessage("user", "Bye");

    @Test
    void splitsTheRequestIntoQuestionAndContext() {
        var request = new ChatRequest("m", List.of(french, hi), 0.5, null, false);

        assertEquals("Hi", request.question());
        assertEquals(request.context(), new ChatRequest("m", List.of(french, bye), 0.5, null, false).context());
    }

    @Test
    void hasAnotherContextWhenAnythingButTheQuestionIsDifferent() {
        var context = new ChatRequest("m", List.of(hi), 0.5, null, false).context();

        assertNotEquals(context, new ChatRequest("other", List.of(hi), 0.5, null, false).context());
        assertNotEquals(context, new ChatRequest("m", List.of(french, hi), 0.5, null, false).context());
        assertNotEquals(context, new ChatRequest("m", List.of(hi), 0.6, null, false).context());
    }
}
