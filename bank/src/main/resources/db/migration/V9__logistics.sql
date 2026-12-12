CREATE TABLE log_service (
    id ${pk}, name VARCHAR(80) NOT NULL, speed VARCHAR(20) NOT NULL, base_fee DECIMAL(8,2) NOT NULL, per_kg DECIMAL(8,2) NOT NULL,
    eta_days INTEGER NOT NULL, description VARCHAR(300)
);
CREATE TABLE log_depot (
    id ${pk}, code VARCHAR(10) NOT NULL, city VARCHAR(80) NOT NULL, country VARCHAR(60) NOT NULL, depot_label VARCHAR(100) NOT NULL
);
CREATE TABLE log_shipment (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(24) NOT NULL, tracking_no VARCHAR(20) NOT NULL,
    service_id BIGINT NOT NULL, origin_id BIGINT NOT NULL, destination_id BIGINT NOT NULL, recipient VARCHAR(120),
    weight_kg DECIMAL(8,2) NOT NULL, parcels INTEGER NOT NULL, cost DECIMAL(10,2), eta_on DATE, contents VARCHAR(200),
    CONSTRAINT fk_log_ship_service FOREIGN KEY (service_id) REFERENCES log_service (id),
    CONSTRAINT fk_log_ship_origin FOREIGN KEY (origin_id) REFERENCES log_depot (id),
    CONSTRAINT fk_log_ship_dest FOREIGN KEY (destination_id) REFERENCES log_depot (id)
);
CREATE INDEX ix_log_ship_user ON log_shipment (username);
CREATE INDEX ix_log_ship_tracking ON log_shipment (tracking_no);
CREATE TABLE log_event (
    id ${pk}, created_at ${ts} NOT NULL, shipment_id BIGINT NOT NULL, status VARCHAR(24) NOT NULL, location VARCHAR(100), note VARCHAR(250),
    CONSTRAINT fk_log_event_ship FOREIGN KEY (shipment_id) REFERENCES log_shipment (id)
);
