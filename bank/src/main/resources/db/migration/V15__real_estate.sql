-- DigiHomes: all properties and people are synthetic demo data.
CREATE TABLE re_property (
    id ${pk}, name VARCHAR(120) NOT NULL, listing_type VARCHAR(10) NOT NULL, property_type VARCHAR(30) NOT NULL, city VARCHAR(60) NOT NULL,
    bedrooms INTEGER NOT NULL, bathrooms INTEGER NOT NULL, area_sqm INTEGER, price DECIMAL(12,2) NOT NULL, listing_status VARCHAR(20) NOT NULL, description VARCHAR(400)
);
CREATE TABLE re_viewing (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, property_id BIGINT NOT NULL,
    viewing_time ${ts} NOT NULL, notes VARCHAR(300),
    CONSTRAINT fk_re_view_prop FOREIGN KEY (property_id) REFERENCES re_property (id)
);
CREATE INDEX ix_re_view_user ON re_viewing (username);
CREATE TABLE re_offer (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, property_id BIGINT NOT NULL,
    amount DECIMAL(12,2) NOT NULL, message VARCHAR(400),
    CONSTRAINT fk_re_offer_prop FOREIGN KEY (property_id) REFERENCES re_property (id)
);
CREATE INDEX ix_re_offer_user ON re_offer (username);
