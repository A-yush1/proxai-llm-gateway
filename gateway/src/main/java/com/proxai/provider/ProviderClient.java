package com.proxai.provider;

import com.proxai.chat.ChatRequest;
import com.proxai.chat.ChatResponse;

/** Knows how to talk to one provider. The rest of the gateway sees only our own request and response. */
public interface ProviderClient {

    /** Gives every piece to the reader as soon as it arrives. Returns the whole answer at the end. */
    ChatResponse ask(ChatRequest request, AnswerReader reader);
}
