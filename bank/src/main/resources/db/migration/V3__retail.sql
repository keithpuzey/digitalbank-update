CREATE TABLE retail_product (
    id ${pk}, sku VARCHAR(40) NOT NULL, name VARCHAR(160) NOT NULL, category VARCHAR(60), brand VARCHAR(60),
    description VARCHAR(1000), price DECIMAL(10,2) NOT NULL, stock INTEGER NOT NULL, rating DECIMAL(3,2), active INTEGER NOT NULL
);
CREATE INDEX ix_retail_product_cat ON retail_product (category);
CREATE TABLE retail_coupon (
    id ${pk}, code VARCHAR(30) NOT NULL, description VARCHAR(200), percent_off INTEGER NOT NULL, active INTEGER NOT NULL
);
CREATE TABLE retail_order (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL,
    subtotal DECIMAL(12,2), discount DECIMAL(12,2), shipping DECIMAL(12,2), total DECIMAL(12,2),
    coupon_code VARCHAR(30), ship_name VARCHAR(120), ship_address VARCHAR(250), payment_method VARCHAR(30)
);
CREATE INDEX ix_retail_order_user ON retail_order (username);
CREATE TABLE retail_order_line (
    id ${pk}, order_id BIGINT NOT NULL, product_id BIGINT NOT NULL, qty INTEGER NOT NULL,
    unit_price DECIMAL(10,2) NOT NULL, line_total DECIMAL(12,2) NOT NULL,
    CONSTRAINT fk_retail_line_order FOREIGN KEY (order_id) REFERENCES retail_order (id),
    CONSTRAINT fk_retail_line_product FOREIGN KEY (product_id) REFERENCES retail_product (id)
);
CREATE TABLE retail_review (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, product_id BIGINT NOT NULL,
    rating INTEGER NOT NULL, review_title VARCHAR(120), review_text VARCHAR(1000),
    CONSTRAINT fk_retail_review_product FOREIGN KEY (product_id) REFERENCES retail_product (id)
);
