package com.proxai.chat;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.proxai.ai.AiService;
import com.proxai.ai.PromptInjectionException;
import com.proxai.cache.ExactCache;
import com.proxai.cache.RedisLock;
import com.proxai.limit.RateLimitedException;
import com.proxai.limit.RateLimiter;
import com.proxai.provider.AnswerReader;
import com.proxai.provider.Providers;
import com.proxai.security.Caller;
import com.proxai.usage.Journey;
import com.proxai.usage.UsageService;

@Service
public class ChatService {

    private final RateLimiter limiter;
    private final ExactCache cache;
    private final RedisLock lock;
    private final AiService ai;
    private final Providers providers;
    private final UsageService usage;

    public ChatService(RateLimiter limiter, ExactCache cache, RedisLock lock, AiService ai, Providers providers,
                       UsageService usage) {
        this.limiter = limiter;
        this.cache = cache;
        this.lock = lock;
        this.ai = ai;
        this.providers = providers;
        this.usage = usage;
    }

    /**
     * With skipCache, the provider is always asked. Its answer then replaces the saved one.
     * The reader gets an answer from a provider piece by piece. An answer from the cache is only returned.
     */
    public Answer answer(ChatRequest request, boolean skipCache, Caller caller, Journey journey, AnswerReader reader) {
        providers.checkModel(request.model());
        var answer = new Answer("failed", null);
        try {
            checkRateLimit(caller, journey);
            answer = skipCache
                    ? askProvider(request, makeSafe(request, journey), caller, journey, reader)
                    : findOrAsk(request, caller, journey, reader);
            return answer;
        } catch (RateLimitedException e) {
            answer = new Answer("limited", null);
            throw e;
        } catch (PromptInjectionException e) {
            answer = new Answer("blocked", null);
            throw e;
        } catch (UserLeftException e) {
            answer = new Answer("stopped", null);
            throw e;
        } finally {
            // Runs in every case, so refused and failed requests are in the log too.
            usage.record(caller, request.model(), answer, journey);
        }
    }

    private void checkRateLimit(Caller caller, Journey journey) {
        var decision = journey.step("Rate limit",
                () -> limiter.check(caller, journey.id()), RateLimiter.Decision::result);
        if (decision.result().equals("limited")) {
            throw new RateLimitedException(decision.waitSeconds());
        }
    }

    private Answer findOrAsk(ChatRequest request, Caller caller, Journey journey, AnswerReader reader) {
        Optional<ChatResponse> saved = journey.step("Exact cache",
                () -> cache.find(caller.projectId(), request), found -> found.isPresent() ? "hit" : "miss");
        if (saved.isPresent()) {
            return new Answer("exact_hit", saved.get());
        }
        return askOnce(request, caller, journey, reader);
    }

    /** Of many equal requests, only the one with the lock does the work. The others wait and share its answer. */
    private Answer askOnce(ChatRequest request, Caller caller, Journey journey, AnswerReader reader) {
        String lockKey = "project:" + caller.projectId() + ":lock:" + cache.hash(request);
        String owner = journey.id().toString();
        try {
            Optional<ChatResponse> shared = journey.step("Lock", () -> {
                if (!lock.take(lockKey, owner)) {
                    lock.waitUntilFree(lockKey);
                }
                // Look again: the request that had the lock has saved its answer by now.
                return cache.find(caller.projectId(), request);
            }, found -> found.isPresent() ? "shared" : "ok");

            if (shared.isPresent()) {
                return new Answer("merged", shared.get());
            }
            return findSimilarOrAsk(request, caller, journey, reader);
        } finally {
            lock.release(lockKey, owner);  // does nothing when the lock is not ours
        }
    }

    private Answer findSimilarOrAsk(ChatRequest request, Caller caller, Journey journey, AnswerReader reader) {
        ChatRequest safeRequest = makeSafe(request, journey);
        AiService.Nearest nearest = journey.step("Semantic cache",
                () -> ai.findSimilar(caller.projectId(), cache.hash(safeRequest.context()), safeRequest.question()),
                found -> (found.response() == null ? "miss" : "similar") + " %.2f".formatted(found.similarity()));
        if (nearest.response() != null) {
            return new Answer("semantic_hit", nearest.response());
        }
        return askProvider(request, safeRequest, caller, journey, reader);
    }

    /** The safe request is the one without personal data. The next equal request is found by the original one. */
    private Answer askProvider(ChatRequest request, ChatRequest safeRequest, Caller caller, Journey journey,
                               AnswerReader reader) {
        Providers.Result result = providers.ask(safeRequest, journey, reader);
        journey.step("Save", () -> ai.save(caller.projectId(), cache.hash(request), cache.hash(safeRequest.context()),
                safeRequest.question(), result.response()), saved -> saved ? "ok" : "failed");
        return new Answer("ok", result.response(), result.provider());
    }

    /** Hides personal data and refuses attacks. Everything that goes to a provider has passed here. */
    private ChatRequest makeSafe(ChatRequest request, Journey journey) {
        AiService.Masked masked = journey.step("Masking", () -> ai.mask(request.messages()),
                result -> result.hidden().isEmpty() ? "ok" : result.hidden().size() + " hidden");
        AiService.InjectionCheck check = journey.step("Injection check",
                () -> ai.checkForInjection(masked.messages()), result -> result.blocked() ? "blocked" : "ok");
        if (check.blocked()) {
            throw new PromptInjectionException();
        }
        return request.withMessages(masked.messages());
    }
}
