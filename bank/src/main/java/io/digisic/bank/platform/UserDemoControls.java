package io.digisic.bank.platform;

import java.net.InetAddress;
import java.net.URI;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * One signed-in user's own demo controls: added delay and errors, UI drift, visual defects, and the address each outside
 * service uses, all applying only to that user's own requests and ending after a time the user chooses. Normal users
 * can set these for themselves; nothing here touches the platform-wide controls.
 */
@Component
public class UserDemoControls {

    public static final String ALL = "*";
    public static final int MAX_MINUTES = 480;

    public static class Entry {
        public int latencyMs, errorPct;
        public boolean drift;
        public Set<String> defects = new LinkedHashSet<>();
        public Timestamp expiresAt, updatedAt;
        public int getLatencyMs() { return latencyMs; }
        public int getErrorPct() { return errorPct; }
        public boolean isDrift() { return drift; }
        public Set<String> getDefects() { return defects; }
        public Timestamp getExpiresAt() { return expiresAt; }
        public boolean has(String d) { return defects.contains(d); }
        boolean live() { return expiresAt == null || expiresAt.getTime() > System.currentTimeMillis(); }
        boolean active() { return live() && (latencyMs > 0 || errorPct > 0 || drift || !defects.isEmpty()); }
        public String token() { return "u" + (updatedAt == null ? 0 : (updatedAt.getTime() / 1000) % 9000); }
    }

    public static class Ext {
        public String mode = "BUILTIN", baseUrl = "";
        public int timeoutMs = 3000, latencyMs, errorPct;
        public Timestamp expiresAt;
        public String getMode() { return mode; }
        public String getBaseUrl() { return baseUrl; }
        public int getTimeoutMs() { return timeoutMs; }
        public int getLatencyMs() { return latencyMs; }
        public int getErrorPct() { return errorPct; }
        public Timestamp getExpiresAt() { return expiresAt; }
        public boolean isExternal() { return "EXTERNAL".equals(mode); }
        boolean live() { return expiresAt == null || expiresAt.getTime() > System.currentTimeMillis(); }
    }

    private final JdbcTemplate jdbc;
    private final VerticalRegistry registry;
    private final boolean allowPrivate;
    private volatile Map<String, Map<String, Entry>> demo = new ConcurrentHashMap<>();
    private volatile Map<String, Map<String, Ext>> ext = new ConcurrentHashMap<>();

    public UserDemoControls(JdbcTemplate jdbc, @org.springframework.context.annotation.Lazy VerticalRegistry registry,
                            @Value("${io.digisic.platform.user-services.allow-private:false}") boolean allowPrivate) {
        this.jdbc = jdbc; this.registry = registry; this.allowPrivate = allowPrivate;
    }

    @Scheduled(fixedDelay = 10000, initialDelay = 25000)
    public void reload() {
        try {
            Map<String, Map<String, Entry>> d = new ConcurrentHashMap<>();
            jdbc.query("SELECT username, vkey, latency_ms, error_pct, drift, defects, expires_at, updated_at FROM platform_my_demo", rs -> {
                Entry e = new Entry();
                e.latencyMs = rs.getInt(3); e.errorPct = rs.getInt(4); e.drift = rs.getInt(5) == 1;
                String df = rs.getString(6);
                if (df != null && !df.isBlank()) for (String x : df.split(",")) e.defects.add(x.trim());
                e.expiresAt = rs.getTimestamp(7); e.updatedAt = rs.getTimestamp(8);
                if (e.live()) d.computeIfAbsent(rs.getString(1), k -> new ConcurrentHashMap<>()).put(rs.getString(2), e);
            });
            demo = d;
            Map<String, Map<String, Ext>> x = new ConcurrentHashMap<>();
            jdbc.query("SELECT username, skey, mode, base_url, timeout_ms, latency_ms, error_pct, expires_at FROM platform_my_ext", rs -> {
                Ext e = new Ext();
                e.mode = rs.getString(3); e.baseUrl = rs.getString(4) == null ? "" : rs.getString(4);
                e.timeoutMs = rs.getInt(5); e.latencyMs = rs.getInt(6); e.errorPct = rs.getInt(7); e.expiresAt = rs.getTimestamp(8);
                if (e.live()) x.computeIfAbsent(rs.getString(1), k -> new ConcurrentHashMap<>()).put(rs.getString(2), e);
            });
            ext = x;
        } catch (Exception ignore) { /* tables not there yet */ }
    }

    /** Cheap check so requests from users without personal controls pay nothing. */
    public boolean anyActive() { return !demo.isEmpty() || !ext.isEmpty(); }

    /** The user's settings that apply to a demo: the all-demos row and the demo's own row, combined. Null when none are active. */
    public Entry effective(String user, String vkey) {
        if (user == null) return null;
        Map<String, Entry> m = demo.get(user);
        if (m == null) return null;
        Entry a = m.get(ALL), b = m.get(vkey);
        boolean ua = a != null && a.active(), ub = b != null && b.active();
        if (!ua && !ub) return null;
        Entry out = new Entry();
        for (Entry e : new Entry[] { ua ? a : null, ub ? b : null }) {
            if (e == null) continue;
            out.latencyMs = Math.max(out.latencyMs, e.latencyMs); out.errorPct = Math.max(out.errorPct, e.errorPct);
            out.drift |= e.drift; out.defects.addAll(e.defects);
            if (out.updatedAt == null || (e.updatedAt != null && e.updatedAt.after(out.updatedAt))) out.updatedAt = e.updatedAt;
        }
        return out;
    }

    /** Raw rows for the user's page (own demo row, may be inactive). */
    public Entry row(String user, String vkey) {
        Map<String, Entry> m = demo.get(user);
        Entry e = m == null ? null : m.get(vkey);
        return e == null ? new Entry() : e;
    }

    public Ext ext(String user, String skey) {
        if (user == null) return null;
        Map<String, Ext> m = ext.get(user);
        Ext e = m == null ? null : m.get(skey);
        return e != null && e.live() ? e : null;
    }

    public Map<String, Object> summary(String user) {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Entry> m = demo.get(user);
        Timestamp until = null;
        if (m != null) for (Entry e : m.values()) if (e.active() && e.expiresAt != null && (until == null || e.expiresAt.after(until))) until = e.expiresAt;
        Map<String, Ext> x = ext.get(user);
        if (x != null) for (Ext e : x.values()) if (e.expiresAt != null && (until == null || e.expiresAt.after(until))) until = e.expiresAt;
        out.put("until", until);
        return out;
    }

    // ------------------------------------------------------------------------------------------------ changes

    public void save(String user, String vkey, int latencyMs, int errorPct, boolean drift, Set<String> defects, int minutes) {
        if (!ALL.equals(vkey)) {
            VerticalDef v = registry.get(vkey);
            if (v == null || v.builtIn) throw new PlatformException("Unknown demo '" + vkey + "'.");
        }
        Set<String> clean = new LinkedHashSet<>();
        for (String d : defects) for (String ok : DemoControls.DEFECTS) if (ok.equals(d)) clean.add(d);
        int l = Math.max(0, Math.min(latencyMs, 10000)), e = Math.max(0, Math.min(errorPct, 100));
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        Timestamp until = Timestamp.valueOf(LocalDateTime.now().plusMinutes(clampMinutes(minutes)));
        String df = String.join(",", clean);
        int n = jdbc.update("UPDATE platform_my_demo SET latency_ms=?, error_pct=?, drift=?, defects=?, expires_at=?, updated_at=? WHERE username=? AND vkey=?",
                l, e, drift ? 1 : 0, df, until, now, user, vkey);
        if (n == 0) jdbc.update("INSERT INTO platform_my_demo (username, vkey, latency_ms, error_pct, drift, defects, expires_at, updated_at) VALUES (?,?,?,?,?,?,?,?)",
                user, vkey, l, e, drift ? 1 : 0, df, until, now);
        Entry en = new Entry();
        en.latencyMs = l; en.errorPct = e; en.drift = drift; en.defects = clean; en.expiresAt = until; en.updatedAt = now;
        Map<String, Map<String, Entry>> copy = new ConcurrentHashMap<>(demo);
        Map<String, Entry> mine = new ConcurrentHashMap<>(copy.getOrDefault(user, Map.of()));
        mine.put(vkey, en);
        copy.put(user, mine);
        demo = copy;
    }

    public void saveExt(String user, String skey, String mode, String baseUrl, int timeoutMs, int latencyMs, int errorPct, int minutes) {
        if (ExternalServices.DEFS.stream().noneMatch(d -> d.key().equals(skey))) throw new PlatformException("Unknown service '" + skey + "'.");
        String m = "EXTERNAL".equalsIgnoreCase(mode) ? "EXTERNAL" : "BUILTIN";
        String url = m.equals("EXTERNAL") ? checkUrl(baseUrl) : "";
        int t = Math.max(500, Math.min(timeoutMs, 15000)), l = Math.max(0, Math.min(latencyMs, 10000)), e = Math.max(0, Math.min(errorPct, 100));
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        Timestamp until = Timestamp.valueOf(LocalDateTime.now().plusMinutes(clampMinutes(minutes)));
        int n = jdbc.update("UPDATE platform_my_ext SET mode=?, base_url=?, timeout_ms=?, latency_ms=?, error_pct=?, expires_at=?, updated_at=? WHERE username=? AND skey=?",
                m, url, t, l, e, until, now, user, skey);
        if (n == 0) jdbc.update("INSERT INTO platform_my_ext (username, skey, mode, base_url, timeout_ms, latency_ms, error_pct, expires_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)",
                user, skey, m, url, t, l, e, until, now);
        Ext en = new Ext();
        en.mode = m; en.baseUrl = url; en.timeoutMs = t; en.latencyMs = l; en.errorPct = e; en.expiresAt = until;
        Map<String, Map<String, Ext>> copy = new ConcurrentHashMap<>(ext);
        Map<String, Ext> mine = new ConcurrentHashMap<>(copy.getOrDefault(user, Map.of()));
        mine.put(skey, en);
        copy.put(user, mine);
        ext = copy;
    }

    /** Removes everything this user has set. */
    public void clear(String user) {
        jdbc.update("DELETE FROM platform_my_demo WHERE username = ?", user);
        jdbc.update("DELETE FROM platform_my_ext WHERE username = ?", user);
        Map<String, Map<String, Entry>> d = new ConcurrentHashMap<>(demo); d.remove(user); demo = d;
        Map<String, Map<String, Ext>> x = new ConcurrentHashMap<>(ext); x.remove(user); ext = x;
    }

    /** Called when a user's data is deleted. */
    public void deleteUser(String user) { clear(user); }

    @Scheduled(fixedDelay = 600000, initialDelay = 120000)
    public void purgeExpired() {
        try {
            Timestamp now = Timestamp.valueOf(LocalDateTime.now());
            jdbc.update("DELETE FROM platform_my_demo WHERE expires_at < ?", now);
            jdbc.update("DELETE FROM platform_my_ext WHERE expires_at < ?", now);
        } catch (Exception ignore) { /* tables not there yet */ }
    }

    // ------------------------------------------------------------------------------------------- address rules

    private static int clampMinutes(int m) { return Math.max(5, Math.min(m <= 0 ? 60 : m, MAX_MINUTES)); }

    /**
     * Users may point a service at their own virtual service. To stop this server being used to reach other machines
     * it only accepts https addresses with a host name or public address, no user name or password in the address,
     * and nothing that resolves to this machine, a private network or a cloud metadata address.
     */
    public String checkUrl(String raw) {
        String u = raw == null ? "" : raw.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        URI uri;
        try { uri = URI.create(u); } catch (Exception e) { throw new PlatformException("That is not a valid address."); }
        if (!"https".equalsIgnoreCase(uri.getScheme())) throw new PlatformException("Use an address that starts with https://");
        if (uri.getHost() == null || uri.getUserInfo() != null) throw new PlatformException("Enter the address without a user name or password, for example https://myservice.example.com/payments-sv");
        if (uri.getQuery() != null || uri.getFragment() != null) throw new PlatformException("Enter the base address only, without ? or # parts.");
        if (u.length() > 280) throw new PlatformException("That address is too long.");
        if (!allowPrivate) assertPublic(uri.getHost());
        return u;
    }

    /** The check made just before each call (it is skipped only when the server is configured to allow private addresses). */
    public void assertAllowed(String host) { if (!allowPrivate) assertPublic(host); }

    /** Checked when the address is saved and again just before each call. */
    public void assertPublic(String host) {
        InetAddress[] all;
        try { all = InetAddress.getAllByName(host); } catch (Exception e) { throw new PlatformException("The host name '" + host + "' could not be found."); }
        for (InetAddress a : all) {
            if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress() || a.isSiteLocalAddress() || a.isMulticastAddress()
                    || isUniqueLocalV6(a) || isCarrierGradeNat(a))
                throw new PlatformException("That address points to a private or local network, which this server does not call for users. "
                        + "Use a public address (for example your BlazeMeter virtual service endpoint).");
        }
    }

    private static boolean isUniqueLocalV6(InetAddress a) {
        byte[] b = a.getAddress();
        return b.length == 16 && (b[0] & 0xfe) == 0xfc;
    }

    private static boolean isCarrierGradeNat(InetAddress a) {
        byte[] b = a.getAddress();
        return b.length == 4 && (b[0] & 0xff) == 100 && (b[1] & 0xc0) == 64;
    }

    public List<ExternalServices.Def> services() { return ExternalServices.DEFS; }
}
