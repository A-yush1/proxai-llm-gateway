package com.proxai.provider;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.proxai.chat.ChatRequest;
import com.proxai.chat.ChatResponse;
import com.proxai.common.Http;
import com.proxai.usage.Journey;

import tools.jackson.core.JacksonException;

/** Asks the providers one after the other, until one answers. */
@Service
public class Providers {

    public record Result(String provider, ChatResponse response) {
    }

    private record Provider(ProviderSettings.Provider settings, ProviderClient client) {
    }

    private static final Logger log = LoggerFactory.getLogger(Providers.class);
    private static final int SHORT_GLITCH_MS = 2000;

    private final List<Provider> providers;
    private final CircuitBreaker breaker;

    public Providers(ProviderSettings settings, CircuitBreaker breaker) {
        this.providers = settings.list().stream()
                .map(provider -> new Provider(provider, clientFor(provider, settings.timeoutSeconds())))
                .toList();
        this.breaker = breaker;
    }

    private static ProviderClient clientFor(ProviderSettings.Provider provider, int timeoutSeconds) {
        RestClient http = Http.streamingClient(provider.url(), timeoutSeconds);
        return switch (provider.format()) {
            case "openai" -> new OpenAiClient(http, provider.key(), provider.limitField());
            case "anthropic" -> new AnthropicClient(http, provider.key());
            default -> throw new IllegalArgumentException("Unknown provider format: " + provider.format());
        };
    }

    public List<String> names() {
        return providers.stream().map(provider -> provider.settings().name()).toList();
    }

    public void checkModel(String model) {
        var known = providers.getFirst().settings().models().keySet();
        if (!known.contains(model)) {
            throw new UnknownModelException(model, known);
        }
    }

    /** The reader gets the answer while it is being written. */
    public Result ask(ChatRequest request, Journey journey, AnswerReader reader) {
        ProviderUnavailableException lastFailure = null;
        for (Provider provider : providers) {
            String name = provider.settings().name();
            if (breaker.isOpen(name)) {
                journey.skip(name);
                continue;
            }
            try {
                ChatResponse response = askWithRetry(provider, request, journey, reader);
                breaker.recordSuccess(name);
                return new Result(name, response);
            } catch (ProviderUnavailableException e) {
                log.warn("{} failed: {}", name, e.getCause().getMessage());
                breaker.recordFailure(name);
                if (reader.hasStarted()) {
                    throw new AnswerBrokeOffException(e);  // another model cannot continue what the user has read
                }
                lastFailure = e;
            }
        }
        throw new ProviderUnavailableException(lastFailure);
    }

    /** A short glitch is often over a moment later. After a long wait, we do not wait for the same provider again. */
    private ChatResponse askWithRetry(Provider provider, ChatRequest request, Journey journey, AnswerReader reader) {
        String name = provider.settings().name();
        long startedAt = System.nanoTime();
        try {
            return journey.step(name, () -> askOnce(provider, request, reader));
        } catch (ProviderUnavailableException e) {
            long waitedMs = (System.nanoTime() - startedAt) / 1_000_000;
            if (waitedMs > SHORT_GLITCH_MS || reader.hasStarted()) {
                throw e;
            }
            pause();
            return journey.step(name + " again", () -> askOnce(provider, request, reader));
        }
    }

    private ChatResponse askOnce(Provider provider, ChatRequest request, AnswerReader reader) {
        String model = provider.settings().models().get(request.model());
        try {
            return provider.client().ask(request.withModel(model), reader);
        } catch (HttpClientErrorException.BadRequest e) {
            throw new ProviderRejectedException(e);  // the request is wrong, so another provider would refuse it too
        } catch (RestClientException | JacksonException e) {
            throw new ProviderUnavailableException(e);
        }
    }

    /** The random time keeps many requests from coming back at the same moment. */
    private void pause() {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextInt(100, 300));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
