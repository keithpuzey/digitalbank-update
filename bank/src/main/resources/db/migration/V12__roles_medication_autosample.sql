-- Tracks which user has already received the automatic sample data in which demo, so it is loaded once only.
CREATE TABLE platform_user_demo (
    username VARCHAR(100) NOT NULL, vertical_key VARCHAR(40) NOT NULL, loaded_at ${ts} NOT NULL,
    CONSTRAINT pk_platform_user_demo PRIMARY KEY (username, vertical_key)
);
-- DigiHealth pharmacist scenario: stock of medicines, and prescriptions issued against an appointment.
CREATE TABLE health_medication (
    id ${pk}, name VARCHAR(100) NOT NULL, strength VARCHAR(40), form VARCHAR(30), stock INTEGER NOT NULL, reorder_level INTEGER NOT NULL
);
ALTER TABLE health_prescription ADD appointment_id BIGINT;
