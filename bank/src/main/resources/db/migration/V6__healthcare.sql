-- All healthcare data is synthetic demo data.
CREATE TABLE health_provider (
    id ${pk}, name VARCHAR(100) NOT NULL, specialty VARCHAR(60) NOT NULL, clinic VARCHAR(100), city VARCHAR(60),
    rating DECIMAL(3,2), accepting_new INTEGER NOT NULL, bio VARCHAR(400)
);
CREATE TABLE health_slot (
    id ${pk}, provider_id BIGINT NOT NULL, slot_label VARCHAR(120) NOT NULL, slot_time ${ts} NOT NULL, status VARCHAR(20) NOT NULL,
    CONSTRAINT fk_health_slot_provider FOREIGN KEY (provider_id) REFERENCES health_provider (id)
);
CREATE INDEX ix_health_slot_status ON health_slot (status);
CREATE TABLE health_appointment (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL,
    provider_id BIGINT, slot_id BIGINT NOT NULL, visit_type VARCHAR(30), reason VARCHAR(400),
    CONSTRAINT fk_health_appt_slot FOREIGN KEY (slot_id) REFERENCES health_slot (id)
);
CREATE INDEX ix_health_appt_user ON health_appointment (username);
CREATE TABLE health_prescription (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(24) NOT NULL,
    medication VARCHAR(100) NOT NULL, dosage VARCHAR(100), refills_left INTEGER NOT NULL, prescriber VARCHAR(100), pharmacy VARCHAR(100)
);
CREATE INDEX ix_health_rx_user ON health_prescription (username);
CREATE TABLE health_lab_result (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, test_name VARCHAR(100) NOT NULL,
    result_value DECIMAL(10,2), unit VARCHAR(20), ref_range VARCHAR(40), flag VARCHAR(10), taken_on DATE
);
CREATE INDEX ix_health_lab_user ON health_lab_result (username);
