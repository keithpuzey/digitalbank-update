-- DigiForge: all manufacturing data is synthetic demo data.
CREATE TABLE mfg_part (
    id ${pk}, sku VARCHAR(20) NOT NULL, name VARCHAR(100) NOT NULL, category VARCHAR(40) NOT NULL, unit_price DECIMAL(10,2) NOT NULL,
    stock INTEGER NOT NULL, lead_time_days INTEGER NOT NULL, description VARCHAR(300)
);
CREATE TABLE mfg_machine (
    id ${pk}, name VARCHAR(100) NOT NULL, line_name VARCHAR(60), status VARCHAR(20) NOT NULL, output_per_hour INTEGER NOT NULL
);
CREATE TABLE mfg_workorder (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(24) NOT NULL, order_no VARCHAR(20) NOT NULL,
    part_id BIGINT NOT NULL, quantity INTEGER NOT NULL, due_date DATE NOT NULL, priority VARCHAR(20) NOT NULL, notes VARCHAR(300), total DECIMAL(12,2) NOT NULL,
    CONSTRAINT fk_mfg_wo_part FOREIGN KEY (part_id) REFERENCES mfg_part (id)
);
CREATE INDEX ix_mfg_wo_user ON mfg_workorder (username);
CREATE TABLE mfg_incident (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, machine_id BIGINT NOT NULL,
    issue_type VARCHAR(40) NOT NULL, description VARCHAR(400),
    CONSTRAINT fk_mfg_inc_machine FOREIGN KEY (machine_id) REFERENCES mfg_machine (id)
);
CREATE INDEX ix_mfg_inc_user ON mfg_incident (username);
