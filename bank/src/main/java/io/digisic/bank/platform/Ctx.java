package io.digisic.bank.platform;

import org.springframework.jdbc.core.JdbcTemplate;

/** Who is doing what, handed to vertical hooks. */
public class Ctx {
    public final String username;
    public final boolean admin;
    public final EntityStore store;
    public final JdbcTemplate jdbc;
    public final VerticalDef vertical;
    /** Scenario role (e.g. doctor) chosen in the web UI, or null. */
    public final String role;

    public Ctx(String username, boolean admin, EntityStore store, VerticalDef vertical) { this(username, admin, store, vertical, null); }

    public Ctx(String username, boolean admin, EntityStore store, VerticalDef vertical, String role) {
        this.username = username; this.admin = admin; this.store = store; this.jdbc = store.jdbc(); this.vertical = vertical; this.role = role;
    }
}
