-- DigiHealth patient billing and insurance eligibility: price list, cover, cost estimates, itemised statements and payment plans. All data is synthetic.
CREATE TABLE health_service (
    id ${pk}, code VARCHAR(20) NOT NULL, name VARCHAR(100) NOT NULL, category VARCHAR(30), price DECIMAL(10,2) NOT NULL, copay_applies INTEGER NOT NULL
);
CREATE TABLE health_coverage (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL,
    insurer VARCHAR(60), plan VARCHAR(60), member_id VARCHAR(30), copay DECIMAL(10,2), deductible DECIMAL(10,2), deductible_met DECIMAL(10,2), coinsurance_pct INTEGER
);
CREATE INDEX ix_health_cov_user ON health_coverage (username);
CREATE TABLE health_estimate (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, service_id BIGINT NOT NULL,
    price DECIMAL(10,2), adjustment DECIMAL(10,2), copay DECIMAL(10,2), deductible_applied DECIMAL(10,2), coinsurance DECIMAL(10,2),
    insurer_pays DECIMAL(10,2), patient_pays DECIMAL(10,2), eligibility_ref VARCHAR(40), note VARCHAR(200),
    CONSTRAINT fk_health_est_service FOREIGN KEY (service_id) REFERENCES health_service (id)
);
CREATE INDEX ix_health_est_user ON health_estimate (username);
CREATE TABLE health_statement (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL,
    statement_no VARCHAR(20), appointment_id BIGINT, issued_on DATE, due_on DATE,
    total_charges DECIMAL(10,2), adjustments DECIMAL(10,2), insurer_paid DECIMAL(10,2), patient_total DECIMAL(10,2), paid_amount DECIMAL(10,2), balance DECIMAL(10,2), notes VARCHAR(200)
);
CREATE INDEX ix_health_stmt_user ON health_statement (username);
CREATE TABLE health_statement_line (
    id ${pk}, statement_id BIGINT NOT NULL, code VARCHAR(20), description VARCHAR(120) NOT NULL, qty INTEGER NOT NULL,
    charge DECIMAL(10,2), adjustment DECIMAL(10,2), insurer_paid DECIMAL(10,2), patient_amount DECIMAL(10,2),
    CONSTRAINT fk_health_line_stmt FOREIGN KEY (statement_id) REFERENCES health_statement (id)
);
CREATE INDEX ix_health_line_stmt ON health_statement_line (statement_id);
CREATE TABLE health_payment_plan (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, plan_no VARCHAR(20), statement_id BIGINT NOT NULL,
    installments VARCHAR(4), total DECIMAL(10,2), installment_amount DECIMAL(10,2), next_due DATE,
    CONSTRAINT fk_health_plan_stmt FOREIGN KEY (statement_id) REFERENCES health_statement (id)
);
CREATE INDEX ix_health_plan_user ON health_payment_plan (username);
CREATE TABLE health_installment (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, plan_id BIGINT NOT NULL, statement_id BIGINT NOT NULL,
    seq INTEGER NOT NULL, due_on DATE, amount DECIMAL(10,2) NOT NULL, paid_on DATE, auth_code VARCHAR(40),
    CONSTRAINT fk_health_inst_plan FOREIGN KEY (plan_id) REFERENCES health_payment_plan (id)
);
CREATE INDEX ix_health_inst_user ON health_installment (username);
