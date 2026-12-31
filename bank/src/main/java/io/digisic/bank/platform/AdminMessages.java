package io.digisic.bank.platform;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.UserService;

/** Messages from signed-in users to the administrator team, shown on the back-office Messages screen. */
@Service
public class AdminMessages {

    public static final String NEW = "NEW", DONE = "DONE";
    public static final int MAX_SUBJECT = 120, MAX_BODY = 1000, MAX_PER_DAY = 20;

    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserService users;

    @Transactional
    public void send(String username, String subject, String body) {
        String s = subject == null ? "" : subject.trim(), b = body == null ? "" : body.trim();
        if (s.isEmpty()) throw new IllegalStateException("Enter a subject.");
        if (b.isEmpty()) throw new IllegalStateException("Enter your message.");
        if (s.length() > MAX_SUBJECT) throw new IllegalStateException("The subject can be at most " + MAX_SUBJECT + " characters.");
        if (b.length() > MAX_BODY) throw new IllegalStateException("The message can be at most " + MAX_BODY + " characters.");
        Integer today = jdbc.queryForObject("SELECT COUNT(*) FROM platform_admin_message WHERE username = ? AND created_at >= ?", Integer.class,
                username, new Date(System.currentTimeMillis() - 24L * 3600 * 1000));
        if (today != null && today >= MAX_PER_DAY) throw new IllegalStateException("You have sent a lot of messages today. Please wait before sending another.");
        jdbc.update("INSERT INTO platform_admin_message (username, subject, body, created_at, status) VALUES (?,?,?,?,?)", username, s, b, new Date(), NEW);
    }

    public static final String GUEST = "guest";
    public static final int MAX_VISITOR_PER_HOUR = 5;
    @Autowired private io.digisic.bank.service.GeoLocationService geo;

    /** A message from someone who is not signed in. At most 5 an hour per IP address. */
    @Transactional
    public void sendVisitor(jakarta.servlet.http.HttpServletRequest req, String name, String email, String subject, String body) {
        String n = name == null ? "" : name.trim(), e = email == null ? "" : email.trim();
        if (n.isEmpty()) throw new IllegalStateException("Enter your name.");
        if (n.length() > 100) throw new IllegalStateException("The name can be at most 100 characters.");
        if (!e.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+") || e.length() > 150) throw new IllegalStateException("Enter a valid email address so we can reply.");
        String s = subject == null ? "" : subject.trim(), b = body == null ? "" : body.trim();
        if (s.isEmpty()) throw new IllegalStateException("Enter a subject.");
        if (b.isEmpty()) throw new IllegalStateException("Enter your message.");
        if (s.length() > MAX_SUBJECT) throw new IllegalStateException("The subject can be at most " + MAX_SUBJECT + " characters.");
        if (b.length() > MAX_BODY) throw new IllegalStateException("The message can be at most " + MAX_BODY + " characters.");
        String ip = geo.clientIp(req);
        if (ip != null) {
            Integer n1 = jdbc.queryForObject("SELECT COUNT(*) FROM platform_admin_message WHERE ip = ? AND created_at >= ?", Integer.class,
                    ip, new Date(System.currentTimeMillis() - 3600_000L));
            if (n1 != null && n1 >= MAX_VISITOR_PER_HOUR) throw new IllegalStateException("Too many messages have been sent from your network address in the last hour. Please try again later.");
        }
        jdbc.update("INSERT INTO platform_admin_message (username, subject, body, created_at, status, contact_name, contact_email, ip) VALUES (?,?,?,?,?,?,?,?)",
                GUEST, s, b, new Date(), NEW, n, e, ip);
    }

    @Transactional(readOnly = true)
    public int unreadCount() {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM platform_admin_message WHERE status = ?", Integer.class, NEW);
        return n == null ? 0 : n;
    }

    /** Newest first. status null = all. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(String status) {
        List<Map<String, Object>> raw = status == null
                ? jdbc.queryForList("SELECT id, username, subject, body, created_at, status, handled_by, handled_at, contact_name, contact_email FROM platform_admin_message ORDER BY created_at DESC, id DESC")
                : jdbc.queryForList("SELECT id, username, subject, body, created_at, status, handled_by, handled_at, contact_name, contact_email FROM platform_admin_message WHERE status = ? ORDER BY created_at DESC, id DESC", status);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> r : raw) {
            Map<String, Object> m = new LinkedHashMap<>();
            String uname = String.valueOf(r.get("username"));
            Users u = users.findByUsername(uname);
            m.put("id", ((Number) r.get("id")).longValue());
            boolean guest = GUEST.equals(uname);
            m.put("username", guest ? r.get("contact_email") + " (visitor, not signed in)" : uname);
            m.put("name", guest ? r.get("contact_name") : u == null || u.getUserProfile() == null ? uname : (u.getUserProfile().getFirstName() + " " + u.getUserProfile().getLastName()));
            m.put("subject", r.get("subject")); m.put("body", r.get("body")); m.put("createdAt", r.get("created_at"));
            m.put("status", r.get("status")); m.put("handledBy", r.get("handled_by")); m.put("handledAt", r.get("handled_at"));
            rows.add(m);
        }
        return rows;
    }

    @Transactional
    public void setDone(long id, String admin, boolean done) {
        if (done) jdbc.update("UPDATE platform_admin_message SET status = ?, handled_by = ?, handled_at = ? WHERE id = ?", DONE, admin, new Date(), id);
        else jdbc.update("UPDATE platform_admin_message SET status = ?, handled_by = NULL, handled_at = NULL WHERE id = ?", NEW, id);
    }

    @Transactional
    public void delete(long id) { jdbc.update("DELETE FROM platform_admin_message WHERE id = ?", id); }
}
