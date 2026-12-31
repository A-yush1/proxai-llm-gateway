package com.proxai.usage;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import tools.jackson.databind.json.JsonMapper;

/** Every query asks for a project id, so one project can never see another project's requests. */
@Repository
public class RequestLogRepository {

    private final JdbcClient db;
    private final JsonMapper json;

    public RequestLogRepository(JdbcClient db, JsonMapper json) {
        this.db = db;
        this.json = json;
    }

    public void save(long projectId, RequestLog log) {
        db.sql("""
                INSERT INTO request_logs (id, project_id, app, model, provider, status, prompt_tokens,
                                          completion_tokens, cost_usd, saved_usd, latency_ms, steps, created_at)
                VALUES (:id, :projectId, :app, :model, :provider, :status, :promptTokens, :completionTokens,
                        :costUsd, :savedUsd, :latencyMs, CAST(:steps AS JSONB), :createdAt)""")
                .param("id", log.id())
                .param("projectId", projectId)
                .param("app", log.app())
                .param("model", log.model())
                .param("provider", log.provider())
                .param("status", log.status())
                .param("promptTokens", log.promptTokens())
                .param("completionTokens", log.completionTokens())
                .param("costUsd", log.costUsd())
                .param("savedUsd", log.savedUsd())
                .param("latencyMs", log.latencyMs())
                .param("steps", json.writeValueAsString(log.steps()))
                .param("createdAt", log.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    public Optional<RequestLog> find(long projectId, UUID id) {
        return db.sql("SELECT * FROM request_logs WHERE project_id = :projectId AND id = :id")
                .param("projectId", projectId)
                .param("id", id)
                .query(this::toRequestLog)
                .optional();
    }

    public List<RequestLog> findNewest(long projectId, ZonedDateTime from, int limit) {
        return db.sql("""
                SELECT * FROM request_logs
                WHERE project_id = :projectId AND created_at >= :from
                ORDER BY created_at DESC
                LIMIT :limit""")
                .param("projectId", projectId)
                .param("from", from.toOffsetDateTime())
                .param("limit", limit)
                .query(this::toRequestLog)
                .list();
    }

    public UsageReport.Totals totals(long projectId, ZonedDateTime from) {
        return db.sql("""
                SELECT count(*)                                                   AS requests,
                       count(*) FILTER (WHERE status = 'exact_hit')               AS exact_hits,
                       count(*) FILTER (WHERE status = 'semantic_hit')            AS semantic_hits,
                       count(*) FILTER (WHERE status = 'merged')                  AS merged,
                       count(*) FILTER (WHERE status = 'limited')                 AS limited,
                       count(*) FILTER (WHERE status = 'blocked')                 AS blocked,
                       count(*) FILTER (WHERE status = 'failed')                  AS failed,
                       count(*) FILTER (WHERE status = 'stopped')                 AS stopped,
                       coalesce(sum(prompt_tokens + completion_tokens)
                                FILTER (WHERE status = 'ok'), 0)                  AS tokens,
                       coalesce(sum(cost_usd), 0)                                 AS cost_usd,
                       coalesce(sum(saved_usd), 0)                                AS saved_usd,
                       count(*) FILTER (WHERE status = 'ok' AND cost_usd IS NULL) AS unknown_cost,
                       percentile_disc(0.50) WITHIN GROUP (ORDER BY latency_ms)
                                FILTER (WHERE status IN ('exact_hit', 'semantic_hit')) AS p50_cache_ms,
                       percentile_disc(0.50) WITHIN GROUP (ORDER BY latency_ms)
                                FILTER (WHERE status = 'ok')                      AS p50_provider_ms,
                       percentile_disc(0.95) WITHIN GROUP (ORDER BY latency_ms)
                                FILTER (WHERE status NOT IN ('limited', 'blocked', 'failed', 'stopped')) AS p95_ms
                FROM request_logs
                WHERE project_id = :projectId AND created_at >= :from""")
                .param("projectId", projectId)
                .param("from", from.toOffsetDateTime())
                .query(UsageReport.Totals.class)
                .single();
    }

    /** One row per bar. generate_series makes the empty bars too, so quiet times show as gaps and not as nothing. */
    public List<UsageReport.Bar> timeline(long projectId, ZonedDateTime from, ZonedDateTime to, String barWidth) {
        return db.sql("""
                SELECT bar                                                 AS time,
                       count(*) FILTER (WHERE log.status = 'exact_hit')    AS exact_hit,
                       count(*) FILTER (WHERE log.status = 'semantic_hit') AS semantic_hit,
                       count(*) FILTER (WHERE log.status = 'merged')       AS merged,
                       count(*) FILTER (WHERE log.status = 'ok')           AS ok,
                       count(*) FILTER (WHERE log.status = 'limited')      AS limited,
                       count(*) FILTER (WHERE log.status = 'blocked')      AS blocked,
                       count(*) FILTER (WHERE log.status = 'failed')       AS failed,
                       count(*) FILTER (WHERE log.status = 'stopped')      AS stopped
                FROM generate_series(CAST(:from AS TIMESTAMPTZ), :to, CAST(:barWidth AS INTERVAL)) AS bar
                LEFT JOIN request_logs log
                       ON log.project_id = :projectId
                      AND log.created_at >= bar
                      AND log.created_at < bar + CAST(:barWidth AS INTERVAL)
                GROUP BY bar
                ORDER BY bar""")
                .param("projectId", projectId)
                .param("from", from.toOffsetDateTime())
                .param("to", to.toOffsetDateTime())
                .param("barWidth", barWidth)
                .query((row, number) -> new UsageReport.Bar(
                        row.getObject("time", OffsetDateTime.class).toInstant(),
                        row.getInt("exact_hit"),
                        row.getInt("semantic_hit"),
                        row.getInt("merged"),
                        row.getInt("ok"),
                        row.getInt("limited"),
                        row.getInt("blocked"),
                        row.getInt("failed"),
                        row.getInt("stopped")))
                .list();
    }

    public List<UsageReport.App> apps(long projectId, ZonedDateTime from) {
        return db.sql("""
                SELECT app                                                                          AS name,
                       count(*)                                                                     AS requests,
                       count(*) FILTER (WHERE status NOT IN ('limited', 'blocked'))                 AS accepted,
                       count(*) FILTER (WHERE status IN ('exact_hit', 'semantic_hit', 'merged'))    AS avoided,
                       coalesce(sum(cost_usd), 0)                                                   AS cost_usd,
                       coalesce(sum(saved_usd), 0)                                                  AS saved_usd
                FROM request_logs
                WHERE project_id = :projectId AND created_at >= :from
                GROUP BY app
                ORDER BY requests DESC, name""")
                .param("projectId", projectId)
                .param("from", from.toOffsetDateTime())
                .query(UsageReport.App.class)
                .list();
    }

    /** How many answers came from each provider. */
    public List<UsageReport.Provider> providers(long projectId, ZonedDateTime from) {
        return db.sql("""
                SELECT provider AS name, count(*) AS answers
                FROM request_logs
                WHERE project_id = :projectId AND created_at >= :from AND status = 'ok' AND provider IS NOT NULL
                GROUP BY provider
                ORDER BY answers DESC, name""")
                .param("projectId", projectId)
                .param("from", from.toOffsetDateTime())
                .query(UsageReport.Provider.class)
                .list();
    }

    private RequestLog toRequestLog(ResultSet row, int number) throws SQLException {
        return new RequestLog(
                row.getObject("id", UUID.class),
                row.getString("app"),
                row.getString("model"),
                row.getString("provider"),
                row.getString("status"),
                row.getObject("prompt_tokens", Integer.class),
                row.getObject("completion_tokens", Integer.class),
                row.getObject("cost_usd", BigDecimal.class),
                row.getObject("saved_usd", BigDecimal.class),
                row.getInt("latency_ms"),
                List.of(json.readValue(row.getString("steps"), Journey.Step[].class)),
                row.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
