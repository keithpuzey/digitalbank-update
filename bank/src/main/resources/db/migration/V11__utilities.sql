CREATE TABLE util_tariff (
    id ${pk}, name VARCHAR(100) NOT NULL, utility VARCHAR(20) NOT NULL, unit_rate DECIMAL(8,4) NOT NULL, standing_charge DECIMAL(8,4) NOT NULL,
    unit_label VARCHAR(10), description VARCHAR(300), active INTEGER NOT NULL
);
CREATE TABLE util_account (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, tariff_id BIGINT NOT NULL,
    premises VARCHAR(200) NOT NULL, meter_no VARCHAR(20) NOT NULL, last_reading DECIMAL(12,2) NOT NULL, balance DECIMAL(10,2) NOT NULL,
    CONSTRAINT fk_util_acct_tariff FOREIGN KEY (tariff_id) REFERENCES util_tariff (id)
);
CREATE INDEX ix_util_acct_user ON util_account (username);
CREATE TABLE util_reading (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, account_id BIGINT NOT NULL, reading_value DECIMAL(12,2) NOT NULL,
    consumption DECIMAL(12,2), read_on DATE,
    CONSTRAINT fk_util_read_acct FOREIGN KEY (account_id) REFERENCES util_account (id)
);
CREATE TABLE util_bill (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, account_id BIGINT NOT NULL,
    period_label VARCHAR(40), units DECIMAL(12,2), amount DECIMAL(10,2) NOT NULL, due_on DATE,
    CONSTRAINT fk_util_bill_acct FOREIGN KEY (account_id) REFERENCES util_account (id)
);
CREATE INDEX ix_util_bill_user ON util_bill (username);
CREATE TABLE util_outage (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, area VARCHAR(100) NOT NULL,
    utility VARCHAR(20) NOT NULL, description VARCHAR(400)
);
