CREATE TABLE ins_product (
    id ${pk}, code VARCHAR(20) NOT NULL, name VARCHAR(120) NOT NULL, product_line VARCHAR(20) NOT NULL,
    base_premium DECIMAL(10,2) NOT NULL, max_cover DECIMAL(12,2) NOT NULL, description VARCHAR(600), active INTEGER NOT NULL
);
CREATE TABLE ins_quote (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, product_id BIGINT NOT NULL,
    cover_amount DECIMAL(12,2) NOT NULL, applicant_age INTEGER NOT NULL, risk_level VARCHAR(10) NOT NULL,
    claim_free_years INTEGER, premium DECIMAL(10,2), valid_until DATE,
    CONSTRAINT fk_ins_quote_product FOREIGN KEY (product_id) REFERENCES ins_product (id)
);
CREATE INDEX ix_ins_quote_user ON ins_quote (username);
CREATE TABLE ins_policy (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, policy_no VARCHAR(20) NOT NULL,
    product_id BIGINT NOT NULL, cover_amount DECIMAL(12,2) NOT NULL, premium DECIMAL(10,2) NOT NULL, start_on DATE, end_on DATE,
    CONSTRAINT fk_ins_policy_product FOREIGN KEY (product_id) REFERENCES ins_product (id)
);
CREATE INDEX ix_ins_policy_user ON ins_policy (username);
CREATE TABLE ins_claim (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, claim_no VARCHAR(20) NOT NULL,
    policy_id BIGINT NOT NULL, incident_on DATE, claim_amount DECIMAL(12,2) NOT NULL, payout DECIMAL(12,2),
    description VARCHAR(800), decision_note VARCHAR(300),
    CONSTRAINT fk_ins_claim_policy FOREIGN KEY (policy_id) REFERENCES ins_policy (id)
);
CREATE INDEX ix_ins_claim_user ON ins_claim (username);
