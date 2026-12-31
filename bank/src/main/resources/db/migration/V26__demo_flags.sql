-- Demo scenario flags a user switches on for their own login (for example "payment declined" in DigiShop). Each one expires.
CREATE TABLE platform_my_flag (
    username VARCHAR(100) NOT NULL, vkey VARCHAR(40) NOT NULL, flag_key VARCHAR(40) NOT NULL, expires_at ${ts}, updated_at ${ts},
    PRIMARY KEY (username, vkey, flag_key)
);
