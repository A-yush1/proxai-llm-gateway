package com.proxai.ai;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.proxai.chat.ChatMessage;
import com.proxai.chat.ChatResponse;
import com.proxai.common.Http;

import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/** Talks to the AI service, our second program, which is written in Python. */
@Component
public class AiService {

    /** The messages without personal data, and the labels that were put in, such as "[EMAIL]". */
    public record Masked(List<ChatMessage> messages, List<String> hidden) {
    }

    /** The most suspicious sentence, and how much it looks like an attack and like a normal text, from 0 to 1. */
    @JsonNaming(SnakeCaseStrategy.class)
    public record InjectionCheck(String sentence, String closestAttack, double attackScore, double normalScore,
                                 boolean blocked) {
    }

    /** How similar the closest saved question is, from 0 to 1. The response is null if it does not mean the same. */
    public record Nearest(double similarity, ChatResponse response) {
    }

    /** Would two questions share an answer? The score is null when the second model was not needed. */
    public record Comparison(double similarity, String zone, Double score, boolean same, Map<String, Double> limits) {
    }

    /** One saved question, for the dashboard. */
    public record Entry(String question, String answer, @JsonProperty("saved_at") Instant savedAt) {
    }

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    private final RestClient http;

    public AiService(@Value("${ai-service.url}") String url, @Value("${ai-service.timeout-seconds}") int timeoutSeconds) {
        this.http = Http.quickClient(url, timeoutSeconds);
    }

    public Masked mask(List<ChatMessage> messages) {
        try {
            return http.post().uri("/mask").body(Map.of("messages", messages)).retrieve().body(Masked.class);
        } catch (RestClientException e) {
            // We cannot tell what is in the messages, so they must not leave the gateway.
            throw new AiServiceUnavailableException(e);
        }
    }

    /** Do the user's messages try to give the model new rules? */
    public InjectionCheck checkForInjection(List<ChatMessage> messages) {
        try {
            return http.post().uri("/check").body(Map.of("messages", messages)).retrieve().body(InjectionCheck.class);
        } catch (RestClientException e) {
            throw new AiServiceUnavailableException(e);
        }
    }

    /** Looks for an answer to a question with the same meaning. The context must be exactly the same. */
    public Nearest findSimilar(long projectId, String context, String question) {
        try {
            var search = Map.of("project_id", projectId, "context", context, "question", question);
            return http.post().uri("/search").body(search).retrieve().body(Nearest.class);
        } catch (RestClientException e) {
            log.warn("The search for a similar question failed: {}", e.getMessage());
            return new Nearest(0, null);
        }
    }

    public Comparison compare(String question, String otherQuestion) {
        try {
            var questions = Map.of("question", question, "other_question", otherQuestion);
            return http.post().uri("/compare").body(questions).retrieve().body(Comparison.class);
        } catch (RestClientException e) {
            throw new AiServiceUnavailableException(e);
        }
    }

    /** Returns false when it did not work. The answer is already paid for, so the caller still gets it. */
    public boolean save(long projectId, String requestHash, String context, String question, ChatResponse response) {
        try {
            var entry = Map.of("project_id", projectId, "request_hash", requestHash, "context", context,
                    "question", question, "response", response);
            http.post().uri("/save").body(entry).retrieve().toBodilessEntity();
            return true;
        } catch (RestClientException e) {
            log.warn("The answer was not saved: {}", e.getMessage());
            return false;
        }
    }

    public List<Entry> entries(long projectId) {
        try {
            return http.get().uri("/projects/{id}/entries", projectId)
                    .retrieve().body(new ParameterizedTypeReference<>() { });
        } catch (RestClientException e) {
            throw new AiServiceUnavailableException(e);
        }
    }

    public void clear(long projectId) {
        try {
            http.delete().uri("/projects/{id}/entries", projectId).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            throw new AiServiceUnavailableException(e);
        }
    }
}
