CREATE TABLE grocery_product (
    id ${pk}, sku VARCHAR(40) NOT NULL, name VARCHAR(160) NOT NULL, aisle VARCHAR(60), unit VARCHAR(30),
    price DECIMAL(8,2) NOT NULL, stock INTEGER NOT NULL, organic INTEGER NOT NULL, dietary VARCHAR(60),
    description VARCHAR(400), active INTEGER NOT NULL
);
CREATE INDEX ix_grocery_product_aisle ON grocery_product (aisle);
CREATE TABLE grocery_slot (
    id ${pk}, slot_label VARCHAR(80) NOT NULL, slot_date DATE NOT NULL, window_label VARCHAR(30), capacity INTEGER NOT NULL,
    booked INTEGER NOT NULL, fee DECIMAL(6,2) NOT NULL
);
CREATE TABLE grocery_order (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(24) NOT NULL, slot_id BIGINT,
    subtotal DECIMAL(10,2), delivery_fee DECIMAL(6,2), total DECIMAL(10,2), delivery_address VARCHAR(250),
    substitutions VARCHAR(20), notes VARCHAR(300),
    CONSTRAINT fk_grocery_order_slot FOREIGN KEY (slot_id) REFERENCES grocery_slot (id)
);
CREATE INDEX ix_grocery_order_user ON grocery_order (username);
CREATE TABLE grocery_order_line (
    id ${pk}, order_id BIGINT NOT NULL, product_id BIGINT NOT NULL, qty INTEGER NOT NULL,
    unit_price DECIMAL(8,2) NOT NULL, line_total DECIMAL(10,2) NOT NULL,
    CONSTRAINT fk_grocery_line_order FOREIGN KEY (order_id) REFERENCES grocery_order (id),
    CONSTRAINT fk_grocery_line_product FOREIGN KEY (product_id) REFERENCES grocery_product (id)
);
