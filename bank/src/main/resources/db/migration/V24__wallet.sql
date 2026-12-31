-- DigiWallet: account applications with an identity check, wallets, payments and top-ups. All people are fictional.
CREATE TABLE wallet_application (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, full_name VARCHAR(120) NOT NULL, date_of_birth DATE,
    email VARCHAR(120), document_ref VARCHAR(40), kyc_ref VARCHAR(40), kyc_score INTEGER, kyc_note VARCHAR(120)
);
CREATE INDEX ix_wallet_app_user ON wallet_application (username);
CREATE TABLE wallet_account (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, label VARCHAR(80) NOT NULL, account_no VARCHAR(20) NOT NULL,
    balance DECIMAL(12,2) NOT NULL, currency VARCHAR(3) NOT NULL
);
CREATE INDEX ix_wallet_account_user ON wallet_account (username);
CREATE TABLE wallet_payment (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, account_id BIGINT NOT NULL, payee VARCHAR(100) NOT NULL,
    amount DECIMAL(10,2) NOT NULL, note VARCHAR(140), auth_code VARCHAR(30),
    CONSTRAINT fk_wallet_pay_acct FOREIGN KEY (account_id) REFERENCES wallet_account (id)
);
CREATE INDEX ix_wallet_pay_user ON wallet_payment (username);
CREATE TABLE wallet_topup (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, account_id BIGINT NOT NULL, amount DECIMAL(10,2) NOT NULL,
    source VARCHAR(30), auth_code VARCHAR(30),
    CONSTRAINT fk_wallet_top_acct FOREIGN KEY (account_id) REFERENCES wallet_account (id)
);
CREATE INDEX ix_wallet_top_user ON wallet_topup (username);
