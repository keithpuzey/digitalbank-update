-- DigiCRM: all companies and people are synthetic demo data.
CREATE TABLE crm_account (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, name VARCHAR(120) NOT NULL,
    industry VARCHAR(40), size_band VARCHAR(20), city VARCHAR(60), website VARCHAR(120), annual_revenue DECIMAL(14,2)
);
CREATE INDEX ix_crm_account_user ON crm_account (username);
CREATE TABLE crm_contact (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, name VARCHAR(120) NOT NULL,
    job_title VARCHAR(80), email VARCHAR(120), phone VARCHAR(40), account_id BIGINT NOT NULL,
    CONSTRAINT fk_crm_contact_acct FOREIGN KEY (account_id) REFERENCES crm_account (id)
);
CREATE INDEX ix_crm_contact_user ON crm_contact (username);
CREATE TABLE crm_lead (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, name VARCHAR(120) NOT NULL,
    company VARCHAR(120) NOT NULL, email VARCHAR(120), source VARCHAR(30), rating VARCHAR(10), notes VARCHAR(300)
);
CREATE INDEX ix_crm_lead_user ON crm_lead (username);
CREATE TABLE crm_opportunity (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, name VARCHAR(120) NOT NULL,
    account_id BIGINT NOT NULL, amount DECIMAL(12,2) NOT NULL, close_date DATE, next_step VARCHAR(200),
    CONSTRAINT fk_crm_opp_acct FOREIGN KEY (account_id) REFERENCES crm_account (id)
);
CREATE INDEX ix_crm_opp_user ON crm_opportunity (username);
CREATE TABLE crm_activity (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, subject VARCHAR(160) NOT NULL,
    activity_type VARCHAR(20) NOT NULL, due_at ${ts} NOT NULL, account_id BIGINT NOT NULL, notes VARCHAR(300),
    CONSTRAINT fk_crm_act_acct FOREIGN KEY (account_id) REFERENCES crm_account (id)
);
CREATE INDEX ix_crm_act_user ON crm_activity (username);
CREATE TABLE crm_case (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, subject VARCHAR(160) NOT NULL,
    account_id BIGINT NOT NULL, priority VARCHAR(10) NOT NULL, description VARCHAR(400),
    CONSTRAINT fk_crm_case_acct FOREIGN KEY (account_id) REFERENCES crm_account (id)
);
CREATE INDEX ix_crm_case_user ON crm_case (username);
