package io.digisic.bank.platform;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

/**
 * Records every request (per vertical) and every business event (order placed, claim paid ...).
 * Rows are buffered in memory and written in batches so tracking does not slow down load tests.
 */
@Component
public class UsageService {

    private static final Logger LOG = LoggerFactory.getLogger(UsageService.class);
    private static final int BATCH = 1000;
    private static final int MAX_BUFFER = 200_000;

    private final JdbcTemplate jdbc;
    private final ConcurrentLinkedQueue<Object[]> requests = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Object[]> events = new ConcurrentLinkedQueue<>();
    private volatile boolean tablesReady;

    public UsageService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public void markReady() { tablesReady = true; }

    public void request(String vertical, String channel, String method, String endpoint, int status, long durationMs, String username) {
        if (requests.size() > MAX_BUFFER) return;
        LocalDateTime now = LocalDateTime.now();
        requests.add(requestRow(now, vertical, channel, method, endpoint, status, (int) Math.min(durationMs, Integer.MAX_VALUE), username, 0));
    }

    public void event(String vertical, String entity, String type, String detail, String username, BigDecimal amount) {
        if (events.size() > MAX_BUFFER) return;
        events.add(eventRow(LocalDateTime.now(), vertical, entity, type, detail, username, amount, 0));
    }

    static Object[] requestRow(LocalDateTime t, String vertical, String channel, String method, String endpoint,
                               int status, int durationMs, String username, int synthetic) {
        return new Object[] { Timestamp.valueOf(t), Timestamp.valueOf(t.truncatedTo(ChronoUnit.HOURS)), Date.valueOf(t.toLocalDate()),
                vertical, channel, method, trim(endpoint, 160), status, durationMs, trim(username, 100), synthetic };
    }

    static Object[] eventRow(LocalDateTime t, String vertical, String entity, String type, String detail, String username,
                             BigDecimal amount, int synthetic) {
        return new Object[] { Timestamp.valueOf(t), Timestamp.valueOf(t.truncatedTo(ChronoUnit.HOURS)), Date.valueOf(t.toLocalDate()),
                vertical, trim(entity, 60), trim(type, 40), trim(detail, 200), trim(username, 100), amount, synthetic };
    }

    private static String trim(String s, int n) { return s == null ? null : (s.length() > n ? s.substring(0, n) : s); }

    @Scheduled(fixedDelayString = "${io.digisic.platform.usage.flush-ms:3000}", initialDelay = 5000)
    @PreDestroy
    public void flush() {
        if (!tablesReady) return;
        try {
            drain(requests, "INSERT INTO platform_request_log (ts, hour_bucket, day_bucket, vertical, channel, method, endpoint, status, duration_ms, username, synthetic) VALUES (?,?,?,?,?,?,?,?,?,?,?)");
            drain(events, "INSERT INTO platform_business_event (ts, hour_bucket, day_bucket, vertical, entity, event_type, detail, username, amount, synthetic) VALUES (?,?,?,?,?,?,?,?,?,?)");
        } catch (Exception e) {
            LOG.warn("Could not write usage rows: {}", e.getMessage());
        }
    }

    private void drain(ConcurrentLinkedQueue<Object[]> q, String sql) {
        List<Object[]> batch = new ArrayList<>(BATCH);
        Object[] row;
        while ((row = q.poll()) != null) {
            batch.add(row);
            if (batch.size() >= BATCH) { jdbc.batchUpdate(sql, batch); batch = new ArrayList<>(BATCH); }
        }
        if (!batch.isEmpty()) jdbc.batchUpdate(sql, batch);
    }

    /** Insert already-built rows (used by the demo history generator). */
    public void insertRequests(List<Object[]> rows) {
        jdbc.batchUpdate("INSERT INTO platform_request_log (ts, hour_bucket, day_bucket, vertical, channel, method, endpoint, status, duration_ms, username, synthetic) VALUES (?,?,?,?,?,?,?,?,?,?,?)", rows);
    }

    public void insertEvents(List<Object[]> rows) {
        jdbc.batchUpdate("INSERT INTO platform_business_event (ts, hour_bucket, day_bucket, vertical, entity, event_type, detail, username, amount, synthetic) VALUES (?,?,?,?,?,?,?,?,?,?)", rows);
    }

    public int purgeOlderThan(int days) {
        Timestamp cut = Timestamp.valueOf(LocalDateTime.now().minusDays(days));
        return jdbc.update("DELETE FROM platform_request_log WHERE ts < ?", cut)
                + jdbc.update("DELETE FROM platform_business_event WHERE ts < ?", cut);
    }
}
