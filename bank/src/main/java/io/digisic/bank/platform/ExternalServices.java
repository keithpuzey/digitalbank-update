package io.digisic.bank.platform;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The outside services the demos depend on (payment gateway, identity check, insurance eligibility, courier dispatch).
 * Each can run as a built-in simulator inside this server, or be pointed at another address (for example a BlazeMeter
 * Service Virtualization service, or a recording proxy in front of the built-in simulator). Every call is logged.
 */
@Component
public class ExternalServices {

    public record Def(String key, String label, String description, String usedBy, String path) {
        public String getKey() { return key; }
        public String getLabel() { return label; }
        public String getDescription() { return description; }
        public String getUsedBy() { return usedBy; }
        /** Every operation path the demos call on this service; the address you enter is placed in front of each. */
        public List<String> getOperations() {
            return switch (key) {
                case "payments" -> List.of("/payments/authorize", "/payments/refund");
                default -> List.of(path);
            };
        }
        public String getOperationsText() { return String.join(" and ", getOperations()); }
        public String getPath() { return path; }
    }

    public static final List<Def> DEFS = List.of(
            new Def("payments", "Payment gateway", "Authorises and refunds card payments. POST /payments/authorize and /payments/refund.", "DigiShop, DigiEvents, DigiDelivery, DigiWallet, DigiHealth, DigiHomes", "/payments/authorize"),
            new Def("identity", "Identity verification", "Checks a person's identity details before an account is opened. POST /identity/verify.", "DigiWallet, DigiHomes", "/identity/verify"),
            new Def("eligibility", "Insurance eligibility", "Checks a patient's cover before an appointment is booked. POST /eligibility/check.", "DigiHealth", "/eligibility/check"),
            new Def("dispatch", "Courier dispatch", "Assigns a courier and estimates the delivery time. POST /dispatch/assign.", "DigiDelivery", "/dispatch/assign"));

    public static class Config {
        public String mode = "BUILTIN";          // BUILTIN or EXTERNAL
        public String baseUrl = "";
        public int timeoutMs = 3000;
        public int latencyMs;
        public int errorPct;
        public String updatedBy;
        public Timestamp updatedAt;
        public String getMode() { return mode; }
        public String getBaseUrl() { return baseUrl; }
        public int getTimeoutMs() { return timeoutMs; }
        public int getLatencyMs() { return latencyMs; }
        public int getErrorPct() { return errorPct; }
        public String getUpdatedBy() { return updatedBy; }
        public Timestamp getUpdatedAt() { return updatedAt; }
        public boolean isExternal() { return "EXTERNAL".equals(mode); }
    }

    public static class Call {
        public final Timestamp time = new Timestamp(System.currentTimeMillis());
        public String service, vertical, mode, target, outcome, user;
        public String getUser() { return user; }
        public int status;
        public long ms;
        public Timestamp getTime() { return time; }
        public String getService() { return service; }
        public String getVertical() { return vertical; }
        public String getMode() { return mode; }
        public String getTarget() { return target; }
        public String getOutcome() { return outcome; }
        public int getStatus() { return status; }
        public long getMs() { return ms; }
    }

    /** Raised when a service cannot be reached or answers with an error; the demo shows the message. */
    public static class ServiceUnavailable extends PlatformException {
        public ServiceUnavailable(String message) { super(message); }
    }

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, Config> configs = new ConcurrentHashMap<>();
    private final ConcurrentLinkedDeque<Call> log = new ConcurrentLinkedDeque<>();
    /** Virtual services in a lab usually have self-signed certificates, so this demo-only client accepts any certificate. */
    private final HttpClient http = newClient();

    private static HttpClient newClient() {
        System.setProperty("jdk.internal.httpclient.disableHostnameVerification", "true");
        HttpClient.Builder b = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5));
        try {
            javax.net.ssl.TrustManager[] all = { new javax.net.ssl.X509TrustManager() {
                public void checkClientTrusted(java.security.cert.X509Certificate[] c, String a) { }
                public void checkServerTrusted(java.security.cert.X509Certificate[] c, String a) { }
                public java.security.cert.X509Certificate[] getAcceptedIssuers() { return new java.security.cert.X509Certificate[0]; }
            } };
            javax.net.ssl.SSLContext ctx = javax.net.ssl.SSLContext.getInstance("TLS");
            ctx.init(null, all, new java.security.SecureRandom());
            b.sslContext(ctx);
        } catch (Exception ignore) { /* fall back to the default trust store */ }
        return b.build();
    }

    private final UserDemoControls userControls;
    private final DemoFlags flags;

    public ExternalServices(JdbcTemplate jdbc, UserDemoControls userControls, DemoFlags flags) {
        this.jdbc = jdbc; this.userControls = userControls; this.flags = flags;
        for (Def d : DEFS) configs.put(d.key(), new Config());
    }

    public List<Def> defs() { return DEFS; }
    public Config config(String key) { return configs.getOrDefault(key, new Config()); }
    public List<Call> recent(int max) {
        List<Call> out = new ArrayList<>();
        for (Call c : log) { out.add(c); if (out.size() >= max) break; }
        return out;
    }

    /** The most recent calls made for one user's requests. */
    public List<Call> recentFor(String user, int max) {
        List<Call> out = new ArrayList<>();
        if (user == null) return out;
        for (Call c : log) { if (user.equals(c.user)) { out.add(c); if (out.size() >= max) break; } }
        return out;
    }

    @Scheduled(fixedDelay = 10000, initialDelay = 20000)
    public void reload() {
        try {
            jdbc.query("SELECT skey, mode, base_url, timeout_ms, latency_ms, error_pct, updated_at, updated_by FROM platform_ext_service", rs -> {
                Config c = new Config();
                c.mode = rs.getString(2); c.baseUrl = rs.getString(3) == null ? "" : rs.getString(3);
                c.timeoutMs = rs.getInt(4); c.latencyMs = rs.getInt(5); c.errorPct = rs.getInt(6);
                c.updatedAt = rs.getTimestamp(7); c.updatedBy = rs.getString(8);
                configs.put(rs.getString(1), c);
            });
        } catch (Exception ignore) { /* table not there yet */ }
    }

    public void save(String key, String mode, String baseUrl, int timeoutMs, int latencyMs, int errorPct, String by) {
        if (DEFS.stream().noneMatch(d -> d.key().equals(key))) throw new PlatformException("Unknown service '" + key + "'.");
        String m = "EXTERNAL".equalsIgnoreCase(mode) ? "EXTERNAL" : "BUILTIN";
        String url = baseUrl == null ? "" : baseUrl.trim();
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        if (m.equals("EXTERNAL") && !(url.startsWith("http://") || url.startsWith("https://")))
            throw new PlatformException("Enter the full address of the service, starting with http:// or https://");
        int t = Math.max(200, Math.min(timeoutMs, 30000)), l = Math.max(0, Math.min(latencyMs, 30000)), e = Math.max(0, Math.min(errorPct, 100));
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        int n = jdbc.update("UPDATE platform_ext_service SET mode=?, base_url=?, timeout_ms=?, latency_ms=?, error_pct=?, updated_at=?, updated_by=? WHERE skey=?",
                m, url, t, l, e, now, by, key);
        if (n == 0) jdbc.update("INSERT INTO platform_ext_service (skey, mode, base_url, timeout_ms, latency_ms, error_pct, updated_at, updated_by) VALUES (?,?,?,?,?,?,?,?)",
                key, m, url, t, l, e, now, by);
        Config c = new Config();
        c.mode = m; c.baseUrl = url; c.timeoutMs = t; c.latencyMs = l; c.errorPct = e; c.updatedAt = now; c.updatedBy = by;
        configs.put(key, c);
    }

    public void resetAll(String by) {
        for (Def d : DEFS) save(d.key(), "BUILTIN", "", 3000, 0, 0, by);
    }

    /** Calls a service. {@code path} is the operation path, for example /payments/authorize. Throws ServiceUnavailable when it cannot be used. */
    public Map<String, Object> call(String service, String path, String vertical, Map<String, Object> request) {
        String who = currentUser();
        Config cfg = config(service);
        UserDemoControls.Ext mine = userControls.ext(who, service);
        if (mine != null) {
            // This user has set their own address or fault settings for this service; they apply to their requests only.
            Config c = new Config();
            c.mode = mine.mode; c.baseUrl = mine.baseUrl; c.timeoutMs = mine.timeoutMs; c.latencyMs = mine.latencyMs; c.errorPct = mine.errorPct;
            cfg = c;
        }
        Call entry = new Call();
        entry.service = service; entry.vertical = vertical; entry.mode = cfg.mode; entry.user = who;
        long t0 = System.nanoTime();
        try {
            if (cfg.latencyMs > 0) sleep(cfg.latencyMs / 2 + ThreadLocalRandom.current().nextInt(cfg.latencyMs / 2 + 1));
            if (cfg.errorPct > 0 && ThreadLocalRandom.current().nextInt(100) < cfg.errorPct) {
                entry.target = cfg.isExternal() ? cfg.baseUrl + path : "built-in " + path; entry.status = 503; entry.outcome = "Injected failure";
                throw new ServiceUnavailable(label(service) + " is not available right now. Please try again in a moment.");
            }
            Map<String, Object> out;
            if (cfg.isExternal()) {
                entry.target = cfg.baseUrl + path;
                if (mine != null) {
                    try { userControls.assertAllowed(URI.create(cfg.baseUrl).getHost()); }
                    catch (PlatformException e) { entry.status = 400; entry.outcome = "Blocked address"; throw new ServiceUnavailable(label(service) + " cannot be called at that address."); }
                }
                out = post(entry, cfg, path, request);
            } else {
                entry.target = "built-in " + path;
                out = ExtSimulators.handle(path, request);
                entry.status = 200;
            }
            Object st = out.get("status");
            entry.outcome = st == null ? "OK" : String.valueOf(st);
            return out;
        } finally {
            entry.ms = (System.nanoTime() - t0) / 1_000_000;
            if (entry.outcome == null) entry.outcome = "Failed";
            log.addFirst(entry);
            while (log.size() > 200) log.pollLast();
        }
    }

    private Map<String, Object> post(Call entry, Config cfg, String path, Map<String, Object> request) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(cfg.baseUrl + path)).timeout(Duration.ofMillis(cfg.timeoutMs))
                    .header("Content-Type", "application/json").header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(request))).build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            entry.status = res.statusCode();
            if (res.statusCode() / 100 != 2) {
                entry.outcome = "HTTP " + res.statusCode();
                throw new ServiceUnavailable(label(path) + " answered with an error (HTTP " + res.statusCode() + ").");
            }
            return mapper.readValue(res.body(), new TypeReference<LinkedHashMap<String, Object>>() {});
        } catch (ServiceUnavailable e) {
            throw e;
        } catch (java.net.http.HttpTimeoutException e) {
            entry.status = 504; entry.outcome = "Timed out";
            throw new ServiceUnavailable(label(path) + " did not answer in time.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailable("The request was interrupted.");
        } catch (Exception e) {
            entry.status = 502; entry.outcome = "Unreachable";
            throw new ServiceUnavailable(label(path) + " could not be reached (" + e.getClass().getSimpleName() + ").");
        }
    }

    private static String currentUser() {
        org.springframework.security.core.Authentication a = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return a == null || !a.isAuthenticated() || "anonymousUser".equals(a.getName()) ? null : a.getName();
    }

    private static String label(String serviceOrPath) {
        for (Def d : DEFS) if (d.key().equals(serviceOrPath) || serviceOrPath.startsWith("/" + d.key() + "/")) return d.label();
        return "The service";
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    // ------------------------------------------------------------------ convenience wrappers used by the verticals

    /** Authorises a payment; returns the authorisation code. Throws PlatformException when declined or unavailable. */
    public String authorizePayment(String vertical, String reference, java.math.BigDecimal amount, String user) {
        flags.failIf(user, vertical, "payment-declined", "Payment declined: the card was refused. Please use another card.");
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("reference", reference); req.put("amount", amount); req.put("currency", "USD"); req.put("customer", user); req.put("source", vertical);
        Map<String, Object> res = call("payments", "/payments/authorize", vertical, req);
        if (!"APPROVED".equals(String.valueOf(res.get("status"))))
            throw new PlatformException("Payment declined" + (res.get("reason") != null ? ": " + res.get("reason") : "") + ". Please use another card.");
        return String.valueOf(res.get("authCode"));
    }

    public void refundPayment(String vertical, String reference, java.math.BigDecimal amount, String user) {
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("reference", reference); req.put("amount", amount); req.put("currency", "USD"); req.put("customer", user); req.put("source", vertical);
        try { call("payments", "/payments/refund", vertical, req); } catch (ServiceUnavailable ignore) { /* the cancellation still stands */ }
    }

    /** Identity check; returns the service answer (status VERIFIED, REJECTED or MANUAL_REVIEW, plus id and score). */
    public Map<String, Object> verifyIdentity(String vertical, String fullName, String user) {
        if (flags.isOn(user, vertical, "identity-rejected")) { Map<String, Object> r = new LinkedHashMap<>(); r.put("id", "kyc_flag"); r.put("status", "REJECTED"); r.put("reason", "scenario flag: identity rejected"); r.put("score", 10); return r; }
        if (flags.isOn(user, vertical, "identity-review")) { Map<String, Object> r = new LinkedHashMap<>(); r.put("id", "kyc_flag"); r.put("status", "MANUAL_REVIEW"); r.put("reason", "scenario flag: manual review"); r.put("score", 55); return r; }
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("fullName", fullName); req.put("customer", user); req.put("source", vertical);
        return call("identity", "/identity/verify", vertical, req);
    }

    /** Insurance eligibility; throws PlatformException when the patient has no cover. */
    public Map<String, Object> checkEligibility(String vertical, String user, String reference) {
        flags.failIf(user, vertical, "not-eligible", "Your insurer says you are not eligible for this visit (no active cover found).");
        if (flags.isOn(user, vertical, "insurer-down")) throw new ServiceUnavailable("Insurance eligibility is not available right now. Please try again in a moment.");
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("customer", user); req.put("reference", reference); req.put("source", vertical);
        Map<String, Object> res = call("eligibility", "/eligibility/check", vertical, req);
        if (!"ELIGIBLE".equals(String.valueOf(res.get("status"))))
            throw new PlatformException("Your insurer says you are not eligible for this visit" + (res.get("reason") != null ? " (" + res.get("reason") + ")" : "") + ".");
        return res;
    }

    /** Courier dispatch; returns the answer with courier and etaMinutes. */
    public Map<String, Object> assignCourier(String vertical, String reference, String address, String user) {
        if (flags.isOn(user, vertical, "dispatch-down")) throw new ServiceUnavailable("Courier dispatch is not available right now. Please try again in a moment.");
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("reference", reference); req.put("address", address); req.put("customer", user); req.put("source", vertical);
        Map<String, Object> res = call("dispatch", "/dispatch/assign", vertical, req);
        if (flags.isOn(user, vertical, "courier-late")) {
            res = new LinkedHashMap<>(res);
            res.put("etaMinutes", HookNum.i(res.get("etaMinutes")) + 25);
        }
        return res;
    }

    private static final class HookNum {
        static int i(Object o) { try { return (int) Double.parseDouble(String.valueOf(o)); } catch (Exception e) { return 0; } }
    }
}
