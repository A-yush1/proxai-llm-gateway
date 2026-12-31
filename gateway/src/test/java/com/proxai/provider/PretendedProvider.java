package com.proxai.provider;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** A tiny web server, so that real HTTP is tested. It gives its replies one after the other, and repeats the last. */
class PretendedProvider implements AutoCloseable {

    /** The body goes out event by event, with a pause before each. */
    record Reply(int status, String body, int pauseMs) {
    }

    static final String FIRST_PIECE = """
            data: {"id": "1", "choices": [{"index": 0, "delta": {"content": "Hel"}, "finish_reason": null}], "usage": null}

            """;
    static final String COMPLETE_ANSWER = FIRST_PIECE + """
            data: {"id": "1", "choices": [{"index": 0, "delta": {"content": "lo!"}, "finish_reason": null}], "usage": null}

            data: {"id": "1", "choices": [{"index": 0, "delta": {}, "finish_reason": "stop"}], "usage": null}

            data: {"id": "1", "choices": [], "usage": {"prompt_tokens": 3, "completion_tokens": 5, "total_tokens": 8}}

            data: [DONE]

            """;
    static final Reply OPENAI_ANSWER = new Reply(200, COMPLETE_ANSWER, 0);
    static final Reply DOWN = new Reply(503, "{}", 0);

    final List<String> requests = new ArrayList<>();
    final CountDownLatch callerLeft = new CountDownLatch(1);
    private final HttpServer server;

    PretendedProvider(Reply... replies) throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/", exchange -> {
            Reply reply = replies[Math.min(requests.size(), replies.length - 1)];
            requests.add(exchange.getRequestURI() + " " + new String(exchange.getRequestBody().readAllBytes()));
            try (exchange) {
                send(reply, exchange);
            } catch (IOException e) {
                callerLeft.countDown();
            }
        });
        server.start();
    }

    private static void send(Reply reply, HttpExchange exchange) throws IOException {
        exchange.sendResponseHeaders(reply.status(), 0);  // 0 means that we do not know the length yet
        for (String event : reply.body().split("(?<=\n\n)")) {
            pause(reply.pauseMs());
            exchange.getResponseBody().write(event.getBytes());
            exchange.getResponseBody().flush();
        }
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    /** The settings of a provider that knows the model "small" by the name "real-name". */
    ProviderSettings.Provider settings(String name) {
        return new ProviderSettings.Provider(name, "openai", url(), "key", "max_tokens", Map.of("small", "real-name"));
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private static void pause(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
