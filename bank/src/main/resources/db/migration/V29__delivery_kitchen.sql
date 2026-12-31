-- The kitchen is placed near each delivery point, so a demo is local wherever the device is.
ALTER TABLE delivery_order ADD kitchen_lat DECIMAL(10,6);
ALTER TABLE delivery_order ADD kitchen_lng DECIMAL(10,6);
ALTER TABLE delivery_order ADD kitchen_name VARCHAR(80);
