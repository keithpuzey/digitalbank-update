-- DigiTravel flight and train scenarios: scheduled services between two cities, and the tickets booked on them.
CREATE TABLE travel_flight (
    id ${pk}, title VARCHAR(200), from_city VARCHAR(80) NOT NULL, from_code VARCHAR(10) NOT NULL, to_city VARCHAR(80) NOT NULL, to_code VARCHAR(10) NOT NULL,
    carrier VARCHAR(80), flight_no VARCHAR(20), cabin VARCHAR(20) NOT NULL, depart_date DATE NOT NULL, depart_time VARCHAR(8) NOT NULL, arrive_time VARCHAR(8),
    duration_min INTEGER, price DECIMAL(10,2) NOT NULL, capacity INTEGER NOT NULL, seats_available INTEGER NOT NULL, details VARCHAR(400), active INTEGER NOT NULL
);
CREATE INDEX ix_travel_flight_route ON travel_flight (from_city, to_city);
CREATE TABLE travel_flight_booking (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, booking_ref VARCHAR(20) NOT NULL,
    flight_id BIGINT NOT NULL, lead_passenger VARCHAR(120), travelers INTEGER NOT NULL, trip VARCHAR(12), meal VARCHAR(20), total DECIMAL(12,2), notes VARCHAR(400),
    CONSTRAINT fk_travel_fbook_flight FOREIGN KEY (flight_id) REFERENCES travel_flight (id)
);
CREATE INDEX ix_travel_fbook_user ON travel_flight_booking (username);
CREATE TABLE travel_train (
    id ${pk}, title VARCHAR(200), from_city VARCHAR(80) NOT NULL, from_station VARCHAR(80), to_city VARCHAR(80) NOT NULL, to_station VARCHAR(80),
    operator VARCHAR(80), train_no VARCHAR(20), coach_class VARCHAR(20) NOT NULL, depart_date DATE NOT NULL, depart_time VARCHAR(8) NOT NULL, arrive_time VARCHAR(8),
    duration_min INTEGER, price DECIMAL(10,2) NOT NULL, capacity INTEGER NOT NULL, seats_available INTEGER NOT NULL, details VARCHAR(400), active INTEGER NOT NULL
);
CREATE INDEX ix_travel_train_route ON travel_train (from_city, to_city);
CREATE TABLE travel_train_booking (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, booking_ref VARCHAR(20) NOT NULL,
    train_id BIGINT NOT NULL, lead_passenger VARCHAR(120), travelers INTEGER NOT NULL, trip VARCHAR(12), seat_pref VARCHAR(20), total DECIMAL(12,2), notes VARCHAR(400),
    CONSTRAINT fk_travel_tbook_train FOREIGN KEY (train_id) REFERENCES travel_train (id)
);
CREATE INDEX ix_travel_tbook_user ON travel_train_booking (username);
