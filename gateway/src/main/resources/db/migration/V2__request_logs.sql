CREATE TABLE request_logs (
    id                UUID PRIMARY KEY,
    project_id        BIGINT NOT NULL REFERENCES projects (id),
    model             TEXT NOT NULL,
    status            TEXT NOT NULL,       -- 'ok' or 'failed'
    prompt_tokens     INT,                 -- empty when there was no answer
    completion_tokens INT,
    cost_usd          NUMERIC,             -- empty when we do not know the price
    latency_ms        INT NOT NULL,
    steps             JSONB NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL
);

CREATE INDEX request_logs_by_project_and_time ON request_logs (project_id, created_at);
