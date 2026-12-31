-- Personal demo controls (one user's own delays, errors, drift, defects and service addresses) and a visit log for location reports.
CREATE TABLE platform_my_demo (
    username VARCHAR(100) NOT NULL, vkey VARCHAR(40) NOT NULL, latency_ms INTEGER NOT NULL, error_pct INTEGER NOT NULL,
    drift INTEGER NOT NULL, defects VARCHAR(120), expires_at ${ts}, updated_at ${ts},
    PRIMARY KEY (username, vkey)
);
CREATE TABLE platform_my_ext (
    username VARCHAR(100) NOT NULL, skey VARCHAR(40) NOT NULL, mode VARCHAR(10) NOT NULL, base_url VARCHAR(300),
    timeout_ms INTEGER NOT NULL, latency_ms INTEGER NOT NULL, error_pct INTEGER NOT NULL, expires_at ${ts}, updated_at ${ts},
    PRIMARY KEY (username, skey)
);
CREATE TABLE platform_visit (
    id ${pk}, ts ${ts} NOT NULL, day_bucket DATE NOT NULL, vertical VARCHAR(40) NOT NULL, username VARCHAR(100) NOT NULL,
    ip VARCHAR(45), location VARCHAR(128), channel VARCHAR(10) NOT NULL, synthetic INTEGER NOT NULL
);
CREATE INDEX ix_pvisit_ts ON platform_visit (ts);
CREATE INDEX ix_pvisit_vertical_day ON platform_visit (vertical, day_bucket);
