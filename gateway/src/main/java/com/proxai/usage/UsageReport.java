package com.proxai.usage;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

public record UsageReport(Totals totals, List<Bar> timeline, List<App> apps, List<Provider> providers) {

    /** The times are null when there was no such answer. */
    @JsonNaming(SnakeCaseStrategy.class)
    public record Totals(int requests,
                         int exactHits,
                         int semanticHits,
                         int merged,
                         int limited,
                         int blocked,
                         int failed,
                         int stopped,
                         long tokens,
                         BigDecimal costUsd,
                         BigDecimal savedUsd,
                         int unknownCost,
                         Integer p50CacheMs,
                         Integer p50ProviderMs,
                         Integer p95Ms) {
    }

    @JsonNaming(SnakeCaseStrategy.class)
    public record Bar(Instant time, int exactHit, int semanticHit, int merged, int ok, int limited, int blocked,
                      int failed, int stopped) {
    }

    /** What one app asked. Accepted are the requests that were not limited or blocked. */
    @JsonNaming(SnakeCaseStrategy.class)
    public record App(String name, int requests, int accepted, int avoided, BigDecimal costUsd, BigDecimal savedUsd) {
    }

    public record Provider(String name, int answers) {
    }
}
