package com.proxai.provider;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.function.Consumer;

import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads server-sent events: the reply stays open, and every piece is a line that starts with "data:". */
class EventStream {

    private static final JsonMapper json = new JsonMapper();

    /** Hands over each event as soon as it arrives. The time limit counts from one piece to the next. */
    static void read(RestClient.RequestHeadersSpec<?> request, Consumer<JsonNode> onEvent) {
        request.exchange((sent, reply) -> {
            if (reply.getStatusCode().isError()) {
                throw reply.createException();
            }
            readEvents(reply.getBody(), onEvent);
            return null;
        }, false);  // Spring must not close the reply: it would wait for the rest of the answer first
    }

    private static void readEvents(InputStream reply, Consumer<JsonNode> onEvent) throws IOException {
        // When we leave early, closing hangs up. The provider stops writing, and we stop paying.
        try (var lines = new BufferedReader(new InputStreamReader(reply, UTF_8))) {
            String line;
            while ((line = lines.readLine()) != null) {
                if (line.startsWith("data:") && !line.endsWith("[DONE]")) {
                    onEvent.accept(json.readTree(line.substring("data:".length())));
                }
            }
        }
    }
}
