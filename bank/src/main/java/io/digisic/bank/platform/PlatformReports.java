package io.digisic.bank.platform;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Read-only aggregate queries over the usage tables that power the admin console and CSV exports. */
@Service
public class PlatformReports {

    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:00");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public static final List<String> METRICS = List.of("requests", "errors", "avg_ms", "active_users", "events", "revenue");

    private final JdbcTemplate jdbc;
    private final VerticalRegistry registry;

    public PlatformReports(JdbcTemplate jdbc, VerticalRegistry registry) {
        this.jdbc = jdbc;
        this.registry = registry;
    }

    /** [from, to] inclusive days as a half-open timestamp window. */
    public static Timestamp[] window(LocalDate from, LocalDate to) {
        return new Timestamp[] { Timestamp.valueOf(from.atStartOfDay()), Timestamp.valueOf(to.plusDays(1).atStartOfDay()) };
    }

    // ---------------------------------------------------------------- summary

    /** One row per vertical with request and business totals for the window. */
    public List<Map<String, Object>> summary(Timestamp from, Timestamp to) {
        Map<String, Map<String, Object>> byKey = new LinkedHashMap<>();
        for (VerticalDef v : registry.all()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", v.key);
            m.put("requests", 0L); m.put("errors", 0L); m.put("avgMs", 0L); m.put("maxMs", 0L); m.put("users", 0L);
            m.put("events", 0L); m.put("revenue", BigDecimal.ZERO);
            m.put("errorRate", 0.0); m.put("p95", 0L);
            byKey.put(v.key, m);
        }
        jdbc.query("SELECT vertical, COUNT(*), SUM(CASE WHEN status >= 500 THEN 1 ELSE 0 END), AVG(duration_ms), MAX(duration_ms), COUNT(DISTINCT username) "
                + "FROM platform_request_log WHERE ts >= ? AND ts < ? GROUP BY vertical", rs -> {
            Map<String, Object> m = byKey.get(rs.getString(1));
            if (m == null) return;
            long req = rs.getLong(2), err = rs.getLong(3);
            m.put("requests", req); m.put("errors", err);
            m.put("avgMs", Math.round(rs.getDouble(4))); m.put("maxMs", rs.getLong(5)); m.put("users", rs.getLong(6));
            m.put("errorRate", req == 0 ? 0.0 : Math.round(err * 1000.0 / req) / 10.0);
        }, from, to);
        jdbc.query("SELECT vertical, COUNT(*), COALESCE(SUM(amount),0) FROM platform_business_event WHERE ts >= ? AND ts < ? AND event_type <> 'RESET' GROUP BY vertical", rs -> {
            Map<String, Object> m = byKey.get(rs.getString(1));
            if (m == null) return;
            m.put("events", rs.getLong(2)); m.put("revenue", rs.getBigDecimal(3));
        }, from, to);
        for (Map<String, Object> m : byKey.values()) {
            if ((Long) m.get("requests") > 0) m.put("p95", p95((String) m.get("key"), from, to));
        }
        return new ArrayList<>(byKey.values());
    }

    /** 95th percentile response time from the most recent 5,000 requests in the window. */
    public long p95(String vertical, Timestamp from, Timestamp to) {
        List<Integer> ds = new ArrayList<>();
        jdbc.query(con -> {
            PreparedStatement ps = con.prepareStatement("SELECT duration_ms FROM platform_request_log WHERE vertical = ? AND ts >= ? AND ts < ? ORDER BY ts DESC");
            ps.setMaxRows(5000);
            ps.setString(1, vertical); ps.setTimestamp(2, from); ps.setTimestamp(3, to);
            return ps;
        }, rs -> { ds.add(rs.getInt(1)); });
        if (ds.isEmpty()) return 0;
        java.util.Collections.sort(ds);
        return ds.get((int) Math.min(ds.size() - 1, Math.floor(ds.size() * 0.95)));
    }

    public Map<String, Object> totals(List<Map<String, Object>> summary) {
        long req = 0, err = 0, ev = 0, weighted = 0;
        BigDecimal rev = BigDecimal.ZERO;
        for (Map<String, Object> m : summary) {
            long r = (Long) m.get("requests");
            req += r; err += (Long) m.get("errors"); ev += (Long) m.get("events");
            weighted += r * (Long) m.get("avgMs");
            rev = rev.add((BigDecimal) m.get("revenue"));
        }
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("requests", req); t.put("errors", err); t.put("events", ev); t.put("revenue", rev);
        t.put("avgMs", req == 0 ? 0 : weighted / req);
        t.put("errorRate", req == 0 ? 0.0 : Math.round(err * 1000.0 / req) / 10.0);
        return t;
    }

    public long distinctUsers(Timestamp from, Timestamp to, String vertical) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(DISTINCT username) FROM platform_request_log WHERE ts >= ? AND ts < ?");
        List<Object> args = new ArrayList<>(Arrays.asList(from, to));
        if (vertical != null) { sql.append(" AND vertical = ?"); args.add(vertical); }
        Long n = jdbc.queryForObject(sql.toString(), Long.class, args.toArray());
        return n == null ? 0 : n;
    }

    // ------------------------------------------------------------ time series

    public static class Series {
        public final List<String> labels = new ArrayList<>();
        public final List<Map<String, Object>> series = new ArrayList<>();
        public List<String> getLabels() { return labels; }
        public List<Map<String, Object>> getSeries() { return series; }
    }

    /** Metric per bucket, optionally one line per vertical. Missing buckets are filled with zero. */
    public Series timeseries(String metric, boolean hourly, Timestamp from, Timestamp to, String vertical, boolean split) {
        if (!METRICS.contains(metric)) metric = "requests";
        boolean fromEvents = metric.equals("events") || metric.equals("revenue");
        String table = fromEvents ? "platform_business_event" : "platform_request_log";
        String bucketCol = hourly ? "hour_bucket" : "day_bucket";
        String valueExpr = switch (metric) {
            case "errors" -> "SUM(CASE WHEN status >= 500 THEN 1 ELSE 0 END)";
            case "avg_ms" -> "AVG(duration_ms)";
            case "active_users" -> "COUNT(DISTINCT username)";
            case "revenue" -> "COALESCE(SUM(amount),0)";
            default -> "COUNT(*)";
        };
        StringBuilder sql = new StringBuilder("SELECT " + bucketCol + ", vertical, " + valueExpr + " FROM " + table + " WHERE ts >= ? AND ts < ?");
        List<Object> args = new ArrayList<>(Arrays.asList(from, to));
        if (vertical != null) { sql.append(" AND vertical = ?"); args.add(vertical); }
        if (fromEvents) sql.append(" AND event_type <> 'RESET'");
        sql.append(" GROUP BY " + bucketCol + ", vertical");

        Series out = new Series();
        List<LocalDateTime> buckets = new ArrayList<>();
        LocalDateTime cur = hourly ? from.toLocalDateTime().withMinute(0).withSecond(0).withNano(0) : from.toLocalDateTime().toLocalDate().atStartOfDay();
        LocalDateTime end = to.toLocalDateTime();
        while (cur.isBefore(end) && buckets.size() < 1000) {
            buckets.add(cur);
            out.labels.add((hourly ? HOUR : DAY).format(cur));
            cur = hourly ? cur.plusHours(1) : cur.plusDays(1);
        }
        Map<String, double[]> data = new LinkedHashMap<>();
        final boolean h = hourly;
        jdbc.query(sql.toString(), rs -> {
            Object b = rs.getObject(1);
            LocalDateTime t = b instanceof java.sql.Date d ? d.toLocalDate().atStartOfDay() : ((Timestamp) b).toLocalDateTime();
            String label = (h ? HOUR : DAY).format(t);
            int idx = out.labels.indexOf(label);
            if (idx < 0) return;
            String key = split ? rs.getString(2) : "all";
            double[] arr = data.computeIfAbsent(key, k -> new double[out.labels.size()]);
            arr[idx] += rs.getBigDecimal(3) == null ? 0 : rs.getBigDecimal(3).setScale(2, RoundingMode.HALF_UP).doubleValue();
        }, args.toArray());

        if (split) {
            for (VerticalDef v : registry.all()) {
                if (vertical != null && !vertical.equals(v.key)) continue;
                double[] arr = data.get(v.key);
                if (arr == null) continue;
                out.series.add(line(v.name, v.color, arr));
            }
        } else {
            double[] arr = data.getOrDefault("all", new double[out.labels.size()]);
            VerticalDef v = vertical == null ? null : registry.get(vertical);
            out.series.add(line(v == null ? "All verticals" : v.name, v == null ? "#2563eb" : v.color, arr));
        }
        return out;
    }

    private static Map<String, Object> line(String name, String color, double[] data) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name); m.put("color", color);
        List<Double> d = new ArrayList<>();
        for (double x : data) d.add(x);
        m.put("data", d);
        return m;
    }

    // --------------------------------------------------------------- rankings

    public List<Map<String, Object>> topEndpoints(Timestamp from, Timestamp to, String vertical, int limit) {
        StringBuilder sql = new StringBuilder("SELECT vertical, method, endpoint, COUNT(*) c, AVG(duration_ms) a, MAX(duration_ms) m, "
                + "SUM(CASE WHEN status >= 500 THEN 1 ELSE 0 END) e FROM platform_request_log WHERE ts >= ? AND ts < ?");
        List<Object> args = new ArrayList<>(Arrays.asList(from, to));
        if (vertical != null) { sql.append(" AND vertical = ?"); args.add(vertical); }
        sql.append(" GROUP BY vertical, method, endpoint ORDER BY c DESC");
        return limited(sql.toString(), args, limit, "vertical", "method", "endpoint", "requests", "avgMs", "maxMs", "errors");
    }

    public List<Map<String, Object>> topUsers(Timestamp from, Timestamp to, String vertical, int limit) {
        StringBuilder sql = new StringBuilder("SELECT username, COUNT(*) c, MAX(ts) last_seen FROM platform_request_log WHERE ts >= ? AND ts < ? AND username IS NOT NULL");
        List<Object> args = new ArrayList<>(Arrays.asList(from, to));
        if (vertical != null) { sql.append(" AND vertical = ?"); args.add(vertical); }
        sql.append(" GROUP BY username ORDER BY c DESC");
        return limited(sql.toString(), args, limit, "username", "requests", "lastSeen");
    }

    public List<Map<String, Object>> eventsByType(Timestamp from, Timestamp to, String vertical, int limit) {
        StringBuilder sql = new StringBuilder("SELECT entity, event_type, COUNT(*) c, COALESCE(SUM(amount),0) a FROM platform_business_event "
                + "WHERE ts >= ? AND ts < ? AND event_type <> 'RESET'");
        List<Object> args = new ArrayList<>(Arrays.asList(from, to));
        if (vertical != null) { sql.append(" AND vertical = ?"); args.add(vertical); }
        sql.append(" GROUP BY entity, event_type ORDER BY c DESC");
        return limited(sql.toString(), args, limit, "entity", "type", "count", "amount");
    }

    public List<Map<String, Object>> statusMix(Timestamp from, Timestamp to, String vertical) {
        StringBuilder sql = new StringBuilder("SELECT CASE WHEN status < 300 THEN '2xx' WHEN status < 400 THEN '3xx' WHEN status < 500 THEN '4xx' ELSE '5xx' END s, COUNT(*) "
                + "FROM platform_request_log WHERE ts >= ? AND ts < ?");
        List<Object> args = new ArrayList<>(Arrays.asList(from, to));
        if (vertical != null) { sql.append(" AND vertical = ?"); args.add(vertical); }
        sql.append(" GROUP BY CASE WHEN status < 300 THEN '2xx' WHEN status < 400 THEN '3xx' WHEN status < 500 THEN '4xx' ELSE '5xx' END ORDER BY 1");
        return limited(sql.toString(), args, 10, "class", "count");
    }

    /** Runs a query keeping only the first {@code limit} rows and naming the columns in order. */
    private List<Map<String, Object>> limited(String sql, List<Object> args, int limit, String... names) {
        List<Map<String, Object>> out = new ArrayList<>();
        jdbc.query(con -> {
            PreparedStatement ps = con.prepareStatement(sql);
            ps.setMaxRows(limit);
            for (int i = 0; i < args.size(); i++) ps.setObject(i + 1, args.get(i));
            return ps;
        }, rs -> {
            Map<String, Object> m = new LinkedHashMap<>();
            for (int i = 0; i < names.length; i++) {
                Object o = rs.getObject(i + 1);
                if (o instanceof BigDecimal b && "avgMs".equals(names[i])) o = b.setScale(0, RoundingMode.HALF_UP).longValue();
                if (o instanceof Double d && "avgMs".equals(names[i])) o = Math.round(d);
                m.put(names[i], o);
            }
            out.add(m);
        });
        return out;
    }

    // ----------------------------------------------------------------- report

    /** Rows for the report table / CSV: one per bucket (and vertical) with every metric. */
    public List<Map<String, Object>> report(boolean hourly, Timestamp from, Timestamp to, String vertical, boolean split) {
        String b = hourly ? "hour_bucket" : "day_bucket";
        Map<String, Map<String, Object>> rows = new java.util.TreeMap<>();
        StringBuilder rq = new StringBuilder("SELECT " + b + ", vertical, COUNT(*), SUM(CASE WHEN status >= 500 THEN 1 ELSE 0 END), AVG(duration_ms), COUNT(DISTINCT username) "
                + "FROM platform_request_log WHERE ts >= ? AND ts < ?");
        StringBuilder ev = new StringBuilder("SELECT " + b + ", vertical, COUNT(*), COALESCE(SUM(amount),0) FROM platform_business_event WHERE ts >= ? AND ts < ? AND event_type <> 'RESET'");
        List<Object> args = new ArrayList<>(Arrays.asList(from, to));
        if (vertical != null) { rq.append(" AND vertical = ?"); ev.append(" AND vertical = ?"); args.add(vertical); }
        String group = " GROUP BY " + b + ", vertical";
        rq.append(group); ev.append(group);
        DateTimeFormatter f = hourly ? HOUR : DAY;
        jdbc.query(rq.toString(), rs -> {
            Map<String, Object> m = row(rows, f, rs.getObject(1), rs.getString(2), split);
            m.put("requests", (Long) m.get("requests") + rs.getLong(3));
            m.put("errors", (Long) m.get("errors") + rs.getLong(4));
            m.put("avgMs", Math.round(rs.getDouble(5)));
            m.put("users", Math.max((Long) m.get("users"), rs.getLong(6)));
        }, args.toArray());
        jdbc.query(ev.toString(), rs -> {
            Map<String, Object> m = row(rows, f, rs.getObject(1), rs.getString(2), split);
            m.put("events", (Long) m.get("events") + rs.getLong(3));
            m.put("revenue", ((BigDecimal) m.get("revenue")).add(rs.getBigDecimal(4)));
        }, args.toArray());
        List<Map<String, Object>> out = new ArrayList<>(rows.values());
        for (Map<String, Object> m : out) {
            long r = (Long) m.get("requests");
            m.put("errorRate", r == 0 ? 0.0 : Math.round((Long) m.get("errors") * 1000.0 / r) / 10.0);
        }
        return out;
    }

    private Map<String, Object> row(Map<String, Map<String, Object>> rows, DateTimeFormatter f, Object bucket, String vertical, boolean split) {
        LocalDateTime t = bucket instanceof java.sql.Date d ? d.toLocalDate().atStartOfDay() : ((Timestamp) bucket).toLocalDateTime();
        String label = f.format(t);
        String key = label + "|" + (split ? vertical : "all");
        return rows.computeIfAbsent(key, k -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("bucket", label);
            VerticalDef v = registry.get(vertical);
            m.put("vertical", split ? (v == null ? vertical : v.name) : "All verticals");
            m.put("requests", 0L); m.put("errors", 0L); m.put("errorRate", 0.0); m.put("avgMs", 0L); m.put("users", 0L);
            m.put("events", 0L); m.put("revenue", BigDecimal.ZERO);
            return m;
        });
    }

    public Map<String, Long> tableCounts() {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("requestLog", count("platform_request_log"));
        m.put("businessEvents", count("platform_business_event"));
        m.put("syntheticRequests", jdbc.queryForObject("SELECT COUNT(*) FROM platform_request_log WHERE synthetic = 1", Long.class));
        return m;
    }

    private long count(String table) {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
        return n == null ? 0 : n;
    }

    /** Row counts per entity table of a vertical, for the admin detail page. */
    public List<Map<String, Object>> entityCounts(VerticalDef v) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (EntityDef e : v.entities.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("entity", e);
            m.put("count", count(e.table));
            out.add(m);
        }
        return out;
    }
}
