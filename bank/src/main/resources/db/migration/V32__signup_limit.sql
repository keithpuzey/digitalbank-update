-- One row per account created from the web form or /api/v1/register, so a single IP address can be capped per hour.
CREATE TABLE platform_signup_log (
    id ${pk}, ip VARCHAR(64) NOT NULL, created_at ${ts} NOT NULL
);
CREATE INDEX ix_platform_signup_log_ip ON platform_signup_log (ip, created_at);
