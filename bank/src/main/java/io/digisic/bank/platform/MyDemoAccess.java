package io.digisic.bank.platform;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.enums.NotificationType;
import io.digisic.bank.model.security.Role;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.repository.RoleRepository;
import io.digisic.bank.service.AuditService;
import io.digisic.bank.service.NotificationService;
import io.digisic.bank.service.UserService;

/**
 * Who may use My demo (personal delay and errors, UI drift, own virtual-service addresses, scenario and look flags).
 * Access is the role {@code ROLE_MYDEMO}, which an administrator gives to accounts that asked for it as Perforce internal users.
 * New registrations have no access. The three sample users keep access (given once, at the first start after this feature arrived).
 */
@Service
public class MyDemoAccess {

    private static final Logger LOG = LoggerFactory.getLogger(MyDemoAccess.class);
    public static final String PENDING = "PENDING", APPROVED = "APPROVED", REJECTED = "REJECTED", REVOKED = "REVOKED";
    private static final List<String> SAMPLE_USERS = List.of("jsmith@demo.io", "nsmith@demo.io", "ksmith@demo.io");

    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserService users;
    @Autowired private RoleRepository roles;
    @Autowired private NotificationService notifications;
    @Autowired private AuditService audit;
    @Autowired private UserDemoControls mine;
    @Autowired private DemoFlags flags;
    @Value("${io.digisic.platform.internal-email-domain:perforce.com}") private String domain;

    public String domain() { return domain; }

    /** The role must exist on databases created before this feature, and the sample users keep My demo. */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void start() {
        try {
            if (roles.findByName(Role.ROLE_MYDEMO) == null) roles.save(new Role(Role.ROLE_MYDEMO));
            for (String name : SAMPLE_USERS) seedSample(name);
        } catch (RuntimeException e) {
            LOG.warn("My demo access: could not prepare the role: {}", e.toString());
        }
    }

    private void seedSample(String username) {
        Users u = users.findByUsername(username);
        if (u == null || status(username) != null) return;
        if (!users.hasRole(u, Role.ROLE_MYDEMO)) users.addRole(u, Role.ROLE_MYDEMO);
        jdbc.update("INSERT INTO platform_my_demo_access (username, perforce_email, status, requested_at, decided_at, decided_by) VALUES (?,?,?,?,?,?)",
                username, null, APPROVED, new Date(), new Date(), "system");
    }

    // ------------------------------------------------------------------ checks

    /** True when the user has the role. Read from the database, so an approval takes effect without signing in again. */
    @Transactional(readOnly = true)
    public boolean has(String username) {
        if (username == null) return false;
        Users u = users.findByUsername(username);
        return u != null && users.hasRole(u, Role.ROLE_MYDEMO);
    }

    /** True when the My demo link should be shown: approved, or a request exists so the person can see where it stands. */
    public boolean showLink(String username) {
        return username != null && (has(username) || status(username) != null);
    }

    public int pendingCount() {
        try { return jdbc.queryForObject("SELECT COUNT(*) FROM platform_my_demo_access WHERE status = ?", Integer.class, PENDING); }
        catch (RuntimeException e) { return 0; }
    }

    public String status(String username) {
        List<String> r = jdbc.queryForList("SELECT status FROM platform_my_demo_access WHERE username = ?", String.class, username);
        return r.isEmpty() ? null : r.get(0);
    }

    public String email(String username) {
        List<String> r = jdbc.queryForList("SELECT perforce_email FROM platform_my_demo_access WHERE username = ?", String.class, username);
        return r.isEmpty() ? null : r.get(0);
    }

    /** A Perforce address: one @ and the Perforce domain, with nothing else in it. */
    public boolean validEmail(String email) {
        if (email == null) return false;
        String e = email.trim().toLowerCase();
        return e.matches("[a-z0-9._%+'-]+@" + java.util.regex.Pattern.quote(domain.toLowerCase()));
    }

    // ------------------------------------------------------------------ requests and decisions

    /** Called when an account is created: a ticked box starts a pending request, an unticked one clears anything left by an older account with the same name. */
    public void registered(String username, boolean internal, String email) {
        jdbc.update("DELETE FROM platform_my_demo_access WHERE username = ?", username);
        if (internal) insertRequest(username, email);
    }

    /** A signed-in user asks for access (or asks again after a rejection or revoke). */
    @Transactional
    public void request(String username, String email) {
        String st = status(username);
        if (APPROVED.equals(st) || has(username)) return;
        jdbc.update("DELETE FROM platform_my_demo_access WHERE username = ?", username);
        insertRequest(username, email.trim());
    }

    private void insertRequest(String username, String email) {
        jdbc.update("INSERT INTO platform_my_demo_access (username, perforce_email, status, requested_at) VALUES (?,?,?,?)",
                username, email == null ? null : email.trim(), PENDING, new Date());
    }

    @Transactional
    public void approve(String admin, String username) { decide(admin, username, APPROVED, "granted"); }

    @Transactional
    public void reject(String admin, String username) { decide(admin, username, REJECTED, "declined"); }

    @Transactional
    public void revoke(String admin, String username) { decide(admin, username, REVOKED, "revoked"); }

    private void decide(String admin, String username, String status, String verb) {
        Users u = users.findByUsername(username);
        if (u == null) throw new IllegalStateException("That user no longer exists.");
        boolean has = users.hasRole(u, Role.ROLE_MYDEMO);
        if (APPROVED.equals(status)) {
            if (!has) users.addRole(u, Role.ROLE_MYDEMO);
        } else {
            if (has) users.removeRole(u, Role.ROLE_MYDEMO);
            // What the person had set up stops applying when access ends.
            mine.clear(username);
            flags.clear(username);
        }
        int n = jdbc.update("UPDATE platform_my_demo_access SET status = ?, decided_at = ?, decided_by = ? WHERE username = ?", status, new Date(), admin, username);
        if (n == 0) jdbc.update("INSERT INTO platform_my_demo_access (username, perforce_email, status, requested_at, decided_at, decided_by) VALUES (?,?,?,?,?,?)",
                username, null, status, new Date(), new Date(), admin);
        audit.record(AuditService.ADMIN_ROLE_CHANGE, username, verb + " " + Role.ROLE_MYDEMO);
        String text = APPROVED.equals(status) ? "Your My demo access was approved. You can now use My demo."
                : REJECTED.equals(status) ? "Your My demo request was not approved." : "Your My demo access was removed.";
        try { notifications.notify(u, NotificationType.ALERT, text, "/my-demo"); } catch (RuntimeException ignore) { /* the decision stands */ }
    }

    // ------------------------------------------------------------------ for the approval screen

    /** Requests with their owner's name, newest first. status null = every status. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(String status) {
        List<Map<String, Object>> rows = new ArrayList<>();
        List<Map<String, Object>> raw = status == null
                ? jdbc.queryForList("SELECT username, perforce_email, status, requested_at, decided_at, decided_by FROM platform_my_demo_access ORDER BY requested_at DESC")
                : jdbc.queryForList("SELECT username, perforce_email, status, requested_at, decided_at, decided_by FROM platform_my_demo_access WHERE status = ? ORDER BY requested_at DESC", status);
        for (Map<String, Object> r : raw) {
            Map<String, Object> m = new LinkedHashMap<>();
            String uname = String.valueOf(r.get("username"));
            Users u = users.findByUsername(uname);
            m.put("username", uname);
            m.put("name", u == null || u.getUserProfile() == null ? uname : (u.getUserProfile().getFirstName() + " " + u.getUserProfile().getLastName()));
            m.put("exists", u != null);
            m.put("perforceEmail", r.get("perforce_email"));
            m.put("status", r.get("status"));
            m.put("requestedAt", r.get("requested_at"));
            m.put("decidedAt", r.get("decided_at"));
            m.put("decidedBy", r.get("decided_by"));
            rows.add(m);
        }
        return rows;
    }
}
