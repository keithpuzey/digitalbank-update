-- Platform tables: vertical registry/settings, request usage log and business events.
CREATE TABLE platform_vertical (
    vkey        VARCHAR(40) PRIMARY KEY,
    enabled     INTEGER NOT NULL,
    latency_ms  INTEGER NOT NULL,
    error_pct   INTEGER NOT NULL,
    seeded_at   ${ts},
    updated_at  ${ts},
    updated_by  VARCHAR(100)
);

CREATE TABLE platform_request_log (
    id           ${pk},
    ts           ${ts} NOT NULL,
    hour_bucket  ${ts} NOT NULL,
    day_bucket   DATE NOT NULL,
    vertical     VARCHAR(40) NOT NULL,
    channel      VARCHAR(10) NOT NULL,
    method       VARCHAR(10) NOT NULL,
    endpoint     VARCHAR(160) NOT NULL,
    status       INTEGER NOT NULL,
    duration_ms  INTEGER NOT NULL,
    username     VARCHAR(100),
    synthetic    INTEGER NOT NULL
);
CREATE INDEX ix_preq_vertical_hour ON platform_request_log (vertical, hour_bucket);
CREATE INDEX ix_preq_ts ON platform_request_log (ts);

CREATE TABLE platform_business_event (
    id           ${pk},
    ts           ${ts} NOT NULL,
    hour_bucket  ${ts} NOT NULL,
    day_bucket   DATE NOT NULL,
    vertical     VARCHAR(40) NOT NULL,
    entity       VARCHAR(60) NOT NULL,
    event_type   VARCHAR(40) NOT NULL,
    detail       VARCHAR(200),
    username     VARCHAR(100),
    amount       DECIMAL(14,2),
    synthetic    INTEGER NOT NULL
);
CREATE INDEX ix_pbev_vertical_day ON platform_business_event (vertical, day_bucket);
CREATE INDEX ix_pbev_ts ON platform_business_event (ts);
