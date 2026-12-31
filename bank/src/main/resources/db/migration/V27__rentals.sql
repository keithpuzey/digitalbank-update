-- DigiHomes rental flow: applications, leases and monthly rent payments. All people and properties are synthetic.
CREATE TABLE re_rental_application (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, property_id BIGINT NOT NULL,
    move_in DATE, term_months INTEGER NOT NULL, occupants INTEGER NOT NULL, monthly_income DECIMAL(12,2) NOT NULL, employer VARCHAR(100),
    has_pets VARCHAR(10), message VARCHAR(400), rent DECIMAL(12,2), affordability DECIMAL(6,2), credit_score INTEGER, screening VARCHAR(20), decision_note VARCHAR(200),
    CONSTRAINT fk_re_app_prop FOREIGN KEY (property_id) REFERENCES re_property (id)
);
CREATE INDEX ix_re_app_user ON re_rental_application (username);
CREATE TABLE re_lease (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(24) NOT NULL, property_id BIGINT NOT NULL,
    lease_no VARCHAR(20), application_id BIGINT, start_date DATE, term_months INTEGER, monthly_rent DECIMAL(12,2), deposit DECIMAL(12,2), signed_on DATE,
    CONSTRAINT fk_re_lease_prop FOREIGN KEY (property_id) REFERENCES re_property (id)
);
CREATE INDEX ix_re_lease_user ON re_lease (username);
CREATE TABLE re_rent_payment (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, lease_id BIGINT NOT NULL,
    due_on DATE, amount DECIMAL(12,2) NOT NULL, paid_on DATE, auth_code VARCHAR(40),
    CONSTRAINT fk_re_rent_lease FOREIGN KEY (lease_id) REFERENCES re_lease (id)
);
CREATE INDEX ix_re_rent_user ON re_rent_payment (username);
