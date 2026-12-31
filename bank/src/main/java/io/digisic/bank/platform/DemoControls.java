package io.digisic.bank.platform;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Switches that turn a demo into a test target: a capacity limit (requests in flight), UI drift (element ids change) and
 * visual defects (misaligned, clipped, overlapping, low contrast). Latency and error rates live in {@link VerticalSettings}
 * and the outside services in {@link ExternalServices}; this class also applies named presets across all of them.
 */
@Component
public class DemoControls {

    public static final String[] DEFECTS = { "misaligned", "truncated", "overlap", "colour" };

    public static class Control {
        public int capacity;                    // 0 = unlimited
        public boolean drift;
        public Set<String> defects = new LinkedHashSet<>();
        public String updatedBy;
        public Timestamp updatedAt;
        public int getCapacity() { return capacity; }
        public boolean isDrift() { return drift; }
        public Set<String> getDefects() { return defects; }
        public String getUpdatedBy() { return updatedBy; }
        public Timestamp getUpdatedAt() { return updatedAt; }
        public boolean has(String d) { return defects.contains(d); }
        /** Changes every time the controls are saved, so each toggle produces new locators. */
        public String token() { return "x" + (updatedAt == null ? 0 : (updatedAt.getTime() / 1000) % 9000); }
        public boolean isActive() { return capacity > 0 || drift || !defects.isEmpty(); }
    }

    private final JdbcTemplate jdbc;
    private final VerticalSettings settings;
    private final ExternalServices external;
    private final VerticalRegistry registry;
    private volatile Map<String, Control> cache = new ConcurrentHashMap<>();

    public DemoControls(JdbcTemplate jdbc, VerticalSettings settings, ExternalServices external, VerticalRegistry registry) {
        this.jdbc = jdbc; this.settings = settings; this.external = external; this.registry = registry;
    }

    @Scheduled(fixedDelay = 10000, initialDelay = 20000)
    public void reload() {
        try {
            Map<String, Control> m = new ConcurrentHashMap<>();
            jdbc.query("SELECT vkey, capacity_limit, drift, defects, updated_at, updated_by FROM platform_demo_control", rs -> {
                Control c = new Control();
                c.capacity = rs.getInt(2); c.drift = rs.getInt(3) == 1;
                String d = rs.getString(4);
                if (d != null && !d.isBlank()) for (String x : d.split(",")) c.defects.add(x.trim());
                c.updatedAt = rs.getTimestamp(5); c.updatedBy = rs.getString(6);
                m.put(rs.getString(1), c);
            });
            cache = m;
        } catch (Exception ignore) { /* table not there yet */ }
    }

    public Control get(String vkey) { Control c = cache.get(vkey); return c == null ? new Control() : c; }

    /** Is anything switched on that the request filter has to act on? */
    public boolean anyActive() { for (Control c : cache.values()) if (c.isActive()) return true; return false; }

    public void save(String vkey, int capacity, boolean drift, Set<String> defects, String by) {
        if (!registry.exists(vkey)) throw new PlatformException("Unknown demo '" + vkey + "'.");
        Set<String> clean = new LinkedHashSet<>();
        for (String d : defects) for (String ok : DEFECTS) if (ok.equals(d)) clean.add(d);
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        int cap = Math.max(0, Math.min(capacity, 100000));
        String d = String.join(",", clean);
        int n = jdbc.update("UPDATE platform_demo_control SET capacity_limit=?, drift=?, defects=?, updated_at=?, updated_by=? WHERE vkey=?",
                cap, drift ? 1 : 0, d, now, by, vkey);
        if (n == 0) jdbc.update("INSERT INTO platform_demo_control (vkey, capacity_limit, drift, defects, updated_at, updated_by) VALUES (?,?,?,?,?,?)",
                vkey, cap, drift ? 1 : 0, d, now, by);
        Control c = new Control();
        c.capacity = cap; c.drift = drift; c.defects = clean; c.updatedAt = now; c.updatedBy = by;
        Map<String, Control> m = new ConcurrentHashMap<>(cache);
        m.put(vkey, c);
        cache = m;
    }

    public void resetAll(String by) {
        settings.clearFaults(by);
        for (VerticalDef v : registry.all()) if (!v.builtIn && cache.containsKey(v.key)) save(v.key, 0, false, Set.of(), by);
        external.resetAll(by);
    }

    /** Named starting points for the demos. */
    public static final String[][] PRESETS = {
        { "clean", "All clean", "Everything back to normal: no delays, errors, limits, drift or defects; built-in services." },
        { "surge", "Traffic surge", "DigiEvents, DigiShop, DigiDelivery and DigiGrocer get a capacity limit of 25 and some latency." },
        { "slow-backend", "Slow back end", "Every demo answers about 1.5 seconds slower." },
        { "slow-payments", "Slow, flaky payments", "The payment gateway answers slowly and fails one call in four." },
        { "payments-down", "Payment gateway down", "Every payment call fails. Good for showing a virtual service taking over." },
        { "ui-drift", "UI drift", "Element ids change in every demo, so recorded scripts stop finding them." },
        { "visual-defects", "Visual defects", "Misaligned buttons, clipped titles, overlaps and low contrast in DigiShop, DigiHealth, DigiDelivery and DigiEvents." },
    };

    public void applyPreset(String name, String by) {
        switch (name) {
            case "clean" -> resetAll(by);
            case "surge" -> {
                for (String k : new String[] { "events", "retail", "delivery", "grocery" }) {
                    if (!registry.exists(k)) continue;
                    Control c = get(k);
                    save(k, 25, c.drift, c.defects, by);
                    VerticalSettings.Setting s = settings.get(k);
                    settings.update(k, s == null || s.enabled, 400, s == null ? 0 : s.errorPct, by);
                }
            }
            case "slow-backend" -> {
                for (VerticalDef v : registry.all()) {
                    if (v.builtIn) continue;
                    VerticalSettings.Setting s = settings.get(v.key);
                    settings.update(v.key, s == null || s.enabled, 1500, s == null ? 0 : s.errorPct, by);
                }
            }
            case "slow-payments" -> external.save("payments", external.config("payments").mode, external.config("payments").baseUrl, 3000, 2500, 25, by);
            case "payments-down" -> external.save("payments", external.config("payments").mode, external.config("payments").baseUrl, 3000, 0, 100, by);
            case "ui-drift" -> {
                for (VerticalDef v : registry.all()) if (!v.builtIn) { Control c = get(v.key); save(v.key, c.capacity, true, c.defects, by); }
            }
            case "visual-defects" -> {
                for (String k : new String[] { "retail", "health", "delivery", "events" }) {
                    if (!registry.exists(k)) continue;
                    Control c = get(k);
                    save(k, c.capacity, c.drift, new LinkedHashSet<>(java.util.List.of(DEFECTS)), by);
                }
            }
            default -> throw new PlatformException("Unknown preset '" + name + "'.");
        }
    }
}
