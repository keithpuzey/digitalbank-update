-- Demo controls: per-demo capacity limit, UI drift and visual defects; settings of the virtualizable external services.
CREATE TABLE platform_demo_control (
    vkey VARCHAR(40) NOT NULL PRIMARY KEY, capacity_limit INTEGER NOT NULL, drift INTEGER NOT NULL, defects VARCHAR(120),
    updated_at ${ts}, updated_by VARCHAR(100)
);
CREATE TABLE platform_ext_service (
    skey VARCHAR(40) NOT NULL PRIMARY KEY, mode VARCHAR(10) NOT NULL, base_url VARCHAR(300), timeout_ms INTEGER NOT NULL,
    latency_ms INTEGER NOT NULL, error_pct INTEGER NOT NULL, updated_at ${ts}, updated_by VARCHAR(100)
);
