package com.proxai.chat;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.IOException;
import java.util.List;

import com.proxai.common.ApiError;
import com.proxai.provider.AnswerReader;

import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/** Sends an answer piece by piece, as server-sent events in OpenAI's format. */
class AnswerStream implements AnswerReader {

    private final HttpServletResponse response;
    private final JsonMapper json;
    private final String id;
    private final String model;
    private boolean started;

    AnswerStream(HttpServletResponse response, JsonMapper json, String id, String model) {
        this.response = response;
        this.json = json;
        this.id = id;
        this.model = model;
    }

    @Override
    public void read(String piece) {
        if (!started) {
            start("MISS");
        }
        send(chunk(new ChatChunk.Delta(null, piece), null, null));
    }

    @Override
    public boolean hasStarted() {
        return started;
    }

    /** Only answers from a provider have been read by now. A saved answer goes out here, in one piece. */
    void finish(ChatResponse answer) {
        if (!started) {
            start("HIT");
            read(answer.text());
        }
        send(chunk(new ChatChunk.Delta(null, null), answer.choices().getFirst().finishReason(), answer.usage()));
        write("[DONE]");
    }

    /** The status 200 is long gone, so the error can only be one more event. OpenAI's library understands it. */
    void fail(ApiError error) {
        send(error);
    }

    private void start(String cache) {
        started = true;
        response.setContentType("text/event-stream");
        response.setHeader("X-Cache", cache);
        send(chunk(new ChatChunk.Delta("assistant", ""), null, null));
    }

    private ChatChunk chunk(ChatChunk.Delta delta, String finishReason, ChatResponse.Usage usage) {
        return new ChatChunk(id, "chat.completion.chunk", model,
                List.of(new ChatChunk.Choice(0, delta, finishReason)), usage);
    }

    private void send(Object event) {
        write(json.writeValueAsString(event));
    }

    /** An empty line ends each event. Without the flush, the pieces would wait here until there are many of them. */
    private void write(String data) {
        try {
            response.getOutputStream().write(("data: " + data + "\n\n").getBytes(UTF_8));
            response.flushBuffer();
        } catch (IOException e) {
            throw new UserLeftException(e);
        }
    }
}
