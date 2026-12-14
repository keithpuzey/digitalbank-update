CREATE TABLE gov_office (
    id ${pk}, name VARCHAR(100) NOT NULL, city VARCHAR(60), address VARCHAR(200), office_label VARCHAR(120) NOT NULL
);
CREATE TABLE gov_service (
    id ${pk}, code VARCHAR(20) NOT NULL, name VARCHAR(120) NOT NULL, department VARCHAR(80), fee DECIMAL(8,2) NOT NULL,
    sla_days INTEGER NOT NULL, description VARCHAR(600), active INTEGER NOT NULL
);
CREATE TABLE gov_application (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, ref_no VARCHAR(24) NOT NULL,
    service_id BIGINT NOT NULL, applicant_name VARCHAR(120) NOT NULL, details VARCHAR(800), fee DECIMAL(8,2), fee_paid VARCHAR(5),
    decision_note VARCHAR(300),
    CONSTRAINT fk_gov_app_service FOREIGN KEY (service_id) REFERENCES gov_service (id)
);
CREATE INDEX ix_gov_app_user ON gov_application (username);
CREATE TABLE gov_appointment (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, office_id BIGINT NOT NULL,
    appt_on DATE NOT NULL, purpose VARCHAR(200),
    CONSTRAINT fk_gov_appt_office FOREIGN KEY (office_id) REFERENCES gov_office (id)
);
