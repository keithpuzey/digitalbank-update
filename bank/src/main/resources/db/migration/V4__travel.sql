CREATE TABLE travel_destination (
    id ${pk}, code VARCHAR(10) NOT NULL, city VARCHAR(80) NOT NULL, country VARCHAR(80) NOT NULL, region VARCHAR(60),
    description VARCHAR(1000), best_season VARCHAR(60)
);
CREATE TABLE travel_offer (
    id ${pk}, kind VARCHAR(20) NOT NULL, title VARCHAR(160) NOT NULL, destination_id BIGINT NOT NULL, origin VARCHAR(80),
    supplier VARCHAR(80), depart_date DATE, nights INTEGER, price DECIMAL(10,2) NOT NULL, capacity INTEGER NOT NULL,
    seats_available INTEGER NOT NULL, details VARCHAR(800), active INTEGER NOT NULL,
    CONSTRAINT fk_travel_offer_dest FOREIGN KEY (destination_id) REFERENCES travel_destination (id)
);
CREATE INDEX ix_travel_offer_kind ON travel_offer (kind);
CREATE TABLE travel_booking (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL,
    booking_ref VARCHAR(20) NOT NULL, offer_id BIGINT NOT NULL, lead_passenger VARCHAR(120), travelers INTEGER NOT NULL,
    total DECIMAL(12,2), notes VARCHAR(400),
    CONSTRAINT fk_travel_booking_offer FOREIGN KEY (offer_id) REFERENCES travel_offer (id)
);
CREATE INDEX ix_travel_booking_user ON travel_booking (username);
