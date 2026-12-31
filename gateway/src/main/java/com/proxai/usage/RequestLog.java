package com.proxai.usage;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

/**
 * One finished request. The status is "ok", "exact_hit", "semantic_hit", "merged", "limited", "blocked", "failed" or
 * "stopped" (the user left before the answer was complete).
 * The provider is null unless one has answered. Numbers are null when we do not know them.
 */
@JsonNaming(SnakeCaseStrategy.class)
public record RequestLog(UUID id,
                         String app,
                         String model,
                         String provider,
                         String status,
                         Integer promptTokens,
                         Integer completionTokens,
                         BigDecimal costUsd,
                         BigDecimal savedUsd,
                         int latencyMs,
                         List<Journey.Step> steps,
                         Instant createdAt) {
}
