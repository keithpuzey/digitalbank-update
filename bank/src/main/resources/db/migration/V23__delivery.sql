-- DigiDelivery: dishes from local kitchens and delivery orders with a live courier position. All kitchens are fictional.
CREATE TABLE delivery_product (
    id ${pk}, name VARCHAR(120) NOT NULL, restaurant VARCHAR(80) NOT NULL, cuisine VARCHAR(30) NOT NULL, price DECIMAL(8,2) NOT NULL, stock INTEGER NOT NULL,
    prep_min INTEGER NOT NULL, veg INTEGER NOT NULL, description VARCHAR(300), active INTEGER NOT NULL
);
CREATE TABLE delivery_order (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(24) NOT NULL,
    subtotal DECIMAL(10,2), delivery_fee DECIMAL(6,2), tip DECIMAL(6,2), total DECIMAL(10,2), delivery_address VARCHAR(250), notes VARCHAR(300),
    dest_lat DECIMAL(10,6), dest_lng DECIMAL(10,6), courier VARCHAR(40), eta_min INTEGER, courier_lat DECIMAL(10,6), courier_lng DECIMAL(10,6),
    auth_code VARCHAR(30), live INTEGER
);
CREATE INDEX ix_delivery_order_user ON delivery_order (username);
CREATE TABLE delivery_order_line (
    id ${pk}, order_id BIGINT NOT NULL, product_id BIGINT NOT NULL, qty INTEGER NOT NULL, unit_price DECIMAL(8,2) NOT NULL, line_total DECIMAL(10,2) NOT NULL,
    CONSTRAINT fk_delivery_line_order FOREIGN KEY (order_id) REFERENCES delivery_order (id),
    CONSTRAINT fk_delivery_line_product FOREIGN KEY (product_id) REFERENCES delivery_product (id)
);
