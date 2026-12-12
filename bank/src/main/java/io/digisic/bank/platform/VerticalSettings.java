package io.digisic.bank.platform;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Administrator controlled switches per vertical: enabled, injected latency and injected error rate.
 * Persisted in platform_vertical and cached in memory (re-read every few seconds so several instances agree).
 */
@Component
public class VerticalSettings {

    public static class Setting {
        public boolean enabled = true;
        public int latencyMs;
        public int errorPct;
        public Timestamp seededAt;
        public Timestamp updatedAt;
        public String updatedBy;
        public boolean isEnabled() { return enabled; }
        public int getLatencyMs() { return latencyMs; }
        public int getErrorPct() { return errorPct; }
        public Timestamp getSeededAt() { return seededAt; }
        public Timestamp getUpdatedAt() { return updatedAt; }
        public String getUpdatedBy() { return updatedBy; }
        public boolean isFaulty() { return latencyMs > 0 || errorPct > 0; }
    }

    private final JdbcTemplate jdbc;
    private volatile Map<String, Setting> cache = new ConcurrentHashMap<>();
    private volatile boolean ready;

    public VerticalSettings(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Called once the schema is migrated. Inserts a row for every vertical that does not have one yet. */
    public void ensureRows(List<String> keys) {
        for (String k : keys) {
            Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM platform_vertical WHERE vkey = ?", Integer.class, k);
            if (n == null || n == 0) {
                jdbc.update("INSERT INTO platform_vertical (vkey, enabled, latency_ms, error_pct, updated_at, updated_by) VALUES (?,?,?,?,?,?)",
                        k, 1, 0, 0, Timestamp.valueOf(LocalDateTime.now()), "system");
            }
        }
        reload();
    }

    @Scheduled(fixedDelay = 15000, initialDelay = 15000)
    public void reload() {
        if (!ready && !tableExists()) return;
        Map<String, Setting> m = new HashMap<>();
        jdbc.query("SELECT vkey, enabled, latency_ms, error_pct, seeded_at, updated_at, updated_by FROM platform_vertical", rs -> {
            Setting s = new Setting();
            s.enabled = rs.getInt(2) == 1;
            s.latencyMs = rs.getInt(3);
            s.errorPct = rs.getInt(4);
            s.seededAt = rs.getTimestamp(5);
            s.updatedAt = rs.getTimestamp(6);
            s.updatedBy = rs.getString(7);
            m.put(rs.getString(1), s);
        });
        cache = new ConcurrentHashMap<>(m);
        ready = true;
    }

    private boolean tableExists() {
        try {
            jdbc.queryForObject("SELECT COUNT(*) FROM platform_vertical", Integer.class);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public Setting get(String key) { return cache.get(key); }

    public boolean isEnabled(String key) {
        Setting s = cache.get(key);
        return s == null || s.enabled;
    }

    public Map<String, Setting> all() { return cache; }

    public void update(String key, boolean enabled, int latencyMs, int errorPct, String by) {
        jdbc.update("UPDATE platform_vertical SET enabled=?, latency_ms=?, error_pct=?, updated_at=?, updated_by=? WHERE vkey=?",
                enabled ? 1 : 0, Math.max(0, Math.min(latencyMs, 30000)), Math.max(0, Math.min(errorPct, 100)),
                Timestamp.valueOf(LocalDateTime.now()), by, key);
        reload();
    }

    public void markSeeded(String key) {
        jdbc.update("UPDATE platform_vertical SET seeded_at=? WHERE vkey=?", Timestamp.valueOf(LocalDateTime.now()), key);
        reload();
    }

    public void clearFaults(String by) {
        jdbc.update("UPDATE platform_vertical SET latency_ms=0, error_pct=0, updated_at=?, updated_by=?",
                Timestamp.valueOf(LocalDateTime.now()), by);
        reload();
    }
}
