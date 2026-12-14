CREATE TABLE tel_plan (
    id ${pk}, name VARCHAR(80) NOT NULL, plan_type VARCHAR(20) NOT NULL, data_gb INTEGER NOT NULL, minutes INTEGER NOT NULL,
    price_month DECIMAL(8,2) NOT NULL, five_g INTEGER NOT NULL, description VARCHAR(300), active INTEGER NOT NULL
);
CREATE TABLE tel_device (
    id ${pk}, name VARCHAR(100) NOT NULL, brand VARCHAR(60), price DECIMAL(8,2) NOT NULL, stock INTEGER NOT NULL,
    description VARCHAR(300), active INTEGER NOT NULL
);
CREATE TABLE tel_subscription (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, plan_id BIGINT NOT NULL,
    msisdn VARCHAR(30) NOT NULL, balance DECIMAL(8,2) NOT NULL, data_used_mb INTEGER NOT NULL, sim_no VARCHAR(30),
    CONSTRAINT fk_tel_sub_plan FOREIGN KEY (plan_id) REFERENCES tel_plan (id)
);
CREATE INDEX ix_tel_sub_user ON tel_subscription (username);
CREATE TABLE tel_topup (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, subscription_id BIGINT NOT NULL,
    amount DECIMAL(8,2) NOT NULL, method VARCHAR(30),
    CONSTRAINT fk_tel_topup_sub FOREIGN KEY (subscription_id) REFERENCES tel_subscription (id)
);
CREATE TABLE tel_usage_day (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, subscription_id BIGINT NOT NULL, usage_on DATE NOT NULL,
    data_mb INTEGER NOT NULL, call_min INTEGER NOT NULL, sms_count INTEGER NOT NULL,
    CONSTRAINT fk_tel_usage_sub FOREIGN KEY (subscription_id) REFERENCES tel_subscription (id)
);
CREATE TABLE tel_device_order (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, device_id BIGINT NOT NULL,
    delivery_address VARCHAR(250), price DECIMAL(8,2),
    CONSTRAINT fk_tel_dorder_device FOREIGN KEY (device_id) REFERENCES tel_device (id)
);
