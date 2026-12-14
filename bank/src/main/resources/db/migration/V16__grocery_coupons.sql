-- DigiGrocer coupon codes (entered in the basket) and the discount recorded on each order.
CREATE TABLE grocery_coupon (
    id ${pk}, code VARCHAR(30) NOT NULL, description VARCHAR(200), percent_off INTEGER NOT NULL, active INTEGER NOT NULL
);
ALTER TABLE grocery_order ADD discount DECIMAL(10,2);
ALTER TABLE grocery_order ADD coupon_code VARCHAR(30);
INSERT INTO grocery_coupon (code, description, percent_off, active) VALUES ('FRESH10', '10% off your shop', 10, 1);
INSERT INTO grocery_coupon (code, description, percent_off, active) VALUES ('WEEKLY5', '5% off, every week', 5, 1);
INSERT INTO grocery_coupon (code, description, percent_off, active) VALUES ('GREEN15', '15% off for new customers', 15, 1);
INSERT INTO grocery_coupon (code, description, percent_off, active) VALUES ('OLDSHOP5', 'Retired code', 5, 0);
