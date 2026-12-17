-- DigiPolicy: Policy & Control Hub (knowledge base with deep hierarchy, cross-links and industry lenses).
CREATE TABLE kb_lens (
    id ${pk}, code VARCHAR(20) NOT NULL, name VARCHAR(60) NOT NULL, icon VARCHAR(30), regulators VARCHAR(200), description VARCHAR(500)
);
CREATE TABLE kb_framework (
    id ${pk}, code VARCHAR(20) NOT NULL, name VARCHAR(100) NOT NULL, issuer VARCHAR(100), description VARCHAR(500)
);
CREATE TABLE kb_domain (
    id ${pk}, code VARCHAR(20) NOT NULL, name VARCHAR(100) NOT NULL, owner VARCHAR(100), summary VARCHAR(500), lenses VARCHAR(120)
);
CREATE TABLE kb_policy (
    id ${pk}, code VARCHAR(20) NOT NULL, domain_id BIGINT NOT NULL, title VARCHAR(140) NOT NULL, summary VARCHAR(400),
    body VARCHAR(1500), lifecycle VARCHAR(20) NOT NULL, version VARCHAR(10), owner VARCHAR(100), review_due DATE, lenses VARCHAR(120),
    CONSTRAINT fk_kb_policy_domain FOREIGN KEY (domain_id) REFERENCES kb_domain (id)
);
CREATE TABLE kb_control (
    id ${pk}, code VARCHAR(20) NOT NULL, policy_id BIGINT NOT NULL, framework_id BIGINT, title VARCHAR(140) NOT NULL, description VARCHAR(600),
    control_type VARCHAR(20) NOT NULL, frequency VARCHAR(20), risk_level VARCHAR(10) NOT NULL, lenses VARCHAR(120),
    CONSTRAINT fk_kb_control_policy FOREIGN KEY (policy_id) REFERENCES kb_policy (id),
    CONSTRAINT fk_kb_control_fw FOREIGN KEY (framework_id) REFERENCES kb_framework (id)
);
CREATE TABLE kb_procedure (
    id ${pk}, code VARCHAR(20) NOT NULL, control_id BIGINT NOT NULL, title VARCHAR(140) NOT NULL, steps VARCHAR(1200),
    role_owner VARCHAR(80), est_minutes INTEGER, lenses VARCHAR(120),
    CONSTRAINT fk_kb_proc_control FOREIGN KEY (control_id) REFERENCES kb_control (id)
);
CREATE TABLE kb_article (
    id ${pk}, code VARCHAR(20) NOT NULL, policy_id BIGINT, title VARCHAR(140) NOT NULL, category VARCHAR(20) NOT NULL, body VARCHAR(1500),
    lenses VARCHAR(120),
    CONSTRAINT fk_kb_article_policy FOREIGN KEY (policy_id) REFERENCES kb_policy (id)
);
CREATE TABLE kb_xref (
    id ${pk}, relation VARCHAR(20) NOT NULL,
    policy_id BIGINT, control_id BIGINT, procedure_id BIGINT, article_id BIGINT,
    t_domain_id BIGINT, t_policy_id BIGINT, t_control_id BIGINT, t_procedure_id BIGINT, t_article_id BIGINT, t_framework_id BIGINT,
    CONSTRAINT fk_kb_xref_s_policy FOREIGN KEY (policy_id) REFERENCES kb_policy (id),
    CONSTRAINT fk_kb_xref_s_control FOREIGN KEY (control_id) REFERENCES kb_control (id),
    CONSTRAINT fk_kb_xref_s_proc FOREIGN KEY (procedure_id) REFERENCES kb_procedure (id),
    CONSTRAINT fk_kb_xref_s_article FOREIGN KEY (article_id) REFERENCES kb_article (id),
    CONSTRAINT fk_kb_xref_t_domain FOREIGN KEY (t_domain_id) REFERENCES kb_domain (id),
    CONSTRAINT fk_kb_xref_t_policy FOREIGN KEY (t_policy_id) REFERENCES kb_policy (id),
    CONSTRAINT fk_kb_xref_t_control FOREIGN KEY (t_control_id) REFERENCES kb_control (id),
    CONSTRAINT fk_kb_xref_t_proc FOREIGN KEY (t_procedure_id) REFERENCES kb_procedure (id),
    CONSTRAINT fk_kb_xref_t_article FOREIGN KEY (t_article_id) REFERENCES kb_article (id),
    CONSTRAINT fk_kb_xref_t_fw FOREIGN KEY (t_framework_id) REFERENCES kb_framework (id)
);
CREATE TABLE kb_tag (
    id ${pk}, lens_id BIGINT NOT NULL, domain_id BIGINT, policy_id BIGINT, control_id BIGINT, procedure_id BIGINT, article_id BIGINT,
    CONSTRAINT fk_kb_tag_lens FOREIGN KEY (lens_id) REFERENCES kb_lens (id),
    CONSTRAINT fk_kb_tag_domain FOREIGN KEY (domain_id) REFERENCES kb_domain (id),
    CONSTRAINT fk_kb_tag_policy FOREIGN KEY (policy_id) REFERENCES kb_policy (id),
    CONSTRAINT fk_kb_tag_control FOREIGN KEY (control_id) REFERENCES kb_control (id),
    CONSTRAINT fk_kb_tag_proc FOREIGN KEY (procedure_id) REFERENCES kb_procedure (id),
    CONSTRAINT fk_kb_tag_article FOREIGN KEY (article_id) REFERENCES kb_article (id)
);
CREATE TABLE kb_ack (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, policy_id BIGINT NOT NULL, comment_text VARCHAR(300),
    CONSTRAINT fk_kb_ack_policy FOREIGN KEY (policy_id) REFERENCES kb_policy (id)
);
CREATE INDEX ix_kb_ack_user ON kb_ack (username);
CREATE TABLE kb_exception (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, status VARCHAR(20) NOT NULL, ref_no VARCHAR(24) NOT NULL,
    policy_id BIGINT NOT NULL, control_id BIGINT, title VARCHAR(140) NOT NULL, justification VARCHAR(600), expires_on DATE, decision_note VARCHAR(300),
    CONSTRAINT fk_kb_exc_policy FOREIGN KEY (policy_id) REFERENCES kb_policy (id),
    CONSTRAINT fk_kb_exc_control FOREIGN KEY (control_id) REFERENCES kb_control (id)
);
CREATE INDEX ix_kb_exc_user ON kb_exception (username);
CREATE TABLE kb_feedback (
    id ${pk}, username VARCHAR(100) NOT NULL, created_at ${ts} NOT NULL, article_id BIGINT NOT NULL, rating VARCHAR(20) NOT NULL, comment_text VARCHAR(300),
    CONSTRAINT fk_kb_fb_article FOREIGN KEY (article_id) REFERENCES kb_article (id)
);
CREATE INDEX ix_kb_fb_user ON kb_feedback (username);
