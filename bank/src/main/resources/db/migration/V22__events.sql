-- DigiEvents: shows, ticket orders. All artists and venues are fictional.
CREATE TABLE events_show (
    id ${pk}, title VARCHAR(140) NOT NULL, performer VARCHAR(100), category VARCHAR(30) NOT NULL, venue VARCHAR(100) NOT NULL, city VARCHAR(60) NOT NULL,
    show_date DATE NOT NULL, show_time VARCHAR(10), price DECIMAL(8,2) NOT NULL, tickets_available INTEGER NOT NULL, per_order_limit INTEGER NOT NULL,
    on_sale INTEGER NOT NULL, description VARCHAR(400)
);
CREATE INDEX ix_events_show_date ON events_show (show_date);
CREATE TABLE events_ticket_order (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, show_id BIGINT NOT NULL, qty INTEGER NOT NULL,
    unit_price DECIMAL(8,2), total DECIMAL(10,2), buyer_name VARCHAR(100), seats VARCHAR(80), auth_code VARCHAR(30),
    CONSTRAINT fk_events_order_show FOREIGN KEY (show_id) REFERENCES events_show (id)
);
CREATE INDEX ix_events_order_user ON events_ticket_order (username);
