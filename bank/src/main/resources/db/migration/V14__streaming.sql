-- DigiStream: all titles, plans and viewing data are synthetic demo data.
CREATE TABLE ent_title (
    id ${pk}, name VARCHAR(120) NOT NULL, content_type VARCHAR(30) NOT NULL, genre VARCHAR(40) NOT NULL, release_year INTEGER, age_rating VARCHAR(10),
    duration_min INTEGER, score DECIMAL(4,2), synopsis VARCHAR(400)
);
CREATE TABLE ent_plan (
    id ${pk}, name VARCHAR(60) NOT NULL, price_monthly DECIMAL(8,2) NOT NULL, max_screens INTEGER NOT NULL, video_quality VARCHAR(10) NOT NULL,
    with_ads INTEGER NOT NULL, description VARCHAR(300)
);
CREATE TABLE ent_subscription (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, plan_id BIGINT NOT NULL,
    amount DECIMAL(8,2) NOT NULL, renews_on DATE, payment_method VARCHAR(30),
    CONSTRAINT fk_ent_sub_plan FOREIGN KEY (plan_id) REFERENCES ent_plan (id)
);
CREATE INDEX ix_ent_sub_user ON ent_subscription (username);
CREATE TABLE ent_watchlist (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, title_id BIGINT NOT NULL,
    CONSTRAINT fk_ent_wl_title FOREIGN KEY (title_id) REFERENCES ent_title (id)
);
CREATE INDEX ix_ent_wl_user ON ent_watchlist (username);
CREATE TABLE ent_review (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, title_id BIGINT NOT NULL, stars INTEGER NOT NULL, review_text VARCHAR(400),
    CONSTRAINT fk_ent_rev_title FOREIGN KEY (title_id) REFERENCES ent_title (id)
);
CREATE INDEX ix_ent_rev_user ON ent_review (username);
