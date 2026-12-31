package io.digisic.bank.platform;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads, resets and generates demo data for the verticals and their usage history. */
@Service
public class DemoDataService {

    private static final Logger LOG = LoggerFactory.getLogger(DemoDataService.class);

    private final VerticalRegistry registry;
    private final EntityStore store;
    private final VerticalSettings settings;
    private final UsageService usage;
    private final JdbcTemplate jdbc;

    public DemoDataService(VerticalRegistry registry, EntityStore store, VerticalSettings settings, UsageService usage, JdbcTemplate jdbc) {
        this.registry = registry;
        this.store = store;
        this.settings = settings;
        this.usage = usage;
        this.jdbc = jdbc;
    }

    // ------------------------------------------------------------- catalogue

    /** Seeds every vertical that has never been seeded. Returns the keys that were seeded. */
    @Transactional
    public List<String> seedMissing() {
        List<String> done = new ArrayList<>();
        for (VerticalModule m : registry.modules()) {
            VerticalSettings.Setting s = settings.get(m.definition().key);
            if (s == null || s.seededAt == null) {
                seed(m.definition().key);
                done.add(m.definition().key);
            } else {
                m.topUp(new Seeder(m.definition(), store));
            }
        }
        return done;
    }

    @Transactional
    public void seed(String vk) {
        VerticalModule m = registry.module(vk);
        if (m == null) return;
        m.seed(new Seeder(m.definition(), store));
        settings.markSeeded(vk);
        LOG.info("Seeded demo data for vertical '{}'", vk);
    }

    /** Deletes every row of the vertical (including customers' records) and loads the catalogue again. */
    @Transactional
    public void reset(String vk, String by) {
        VerticalModule m = registry.module(vk);
        if (m == null) throw new PlatformException("Unknown vertical.", 404);
        for (EntityDef e : m.definition().deleteOrder()) jdbc.update("DELETE FROM " + e.table);
        m.seed(new Seeder(m.definition(), store));
        settings.markSeeded(vk);
        usage.event(vk, "vertical", "RESET", "Demo data reset", by, null);
    }

    // ---------------------------------------------------------- user samples

    /** Creates realistic personal sample data (orders, policies, appointments ...) for one user. */
    @Transactional
    public void sampleDataFor(String vk, String username) {
        VerticalModule m = registry.module(vk);
        if (m == null) throw new PlatformException("Unknown vertical.", 404);
        m.seedUser(new Seeder(m.definition(), store), username);
        markSampleLoaded(vk, username);
        usage.event(vk, "vertical", "SAMPLE_DATA", "Sample data created", username, null);
    }

    /** Loads the sample data the first time a user enters a demo; later visits (and Clear my data) never reload it. */
    @Transactional
    public boolean ensureSampleData(String vk, String username) {
        if (username == null || sampleLoaded(vk, username)) return false;
        VerticalModule m = registry.module(vk);
        if (m == null || m.definition().builtIn) return false;
        markSampleLoaded(vk, username);
        m.seedUser(new Seeder(m.definition(), store), username);
        usage.event(vk, "vertical", "SAMPLE_DATA", "Sample data created on first sign-in", username, null);
        return true;
    }

    private boolean sampleLoaded(String vk, String username) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM platform_user_demo WHERE username = ? AND vertical_key = ?", Integer.class, username, vk);
        return n != null && n > 0;
    }

    private void markSampleLoaded(String vk, String username) {
        if (!sampleLoaded(vk, username))
            jdbc.update("INSERT INTO platform_user_demo (username, vertical_key, loaded_at) VALUES (?, ?, ?)", username, vk, new java.sql.Timestamp(System.currentTimeMillis()));
    }

    @Transactional
    public void clearUserData(String vk, String username) {
        VerticalModule m = registry.module(vk);
        if (m == null) throw new PlatformException("Unknown vertical.", 404);
        VerticalDef v = m.definition();
        for (EntityDef e : v.deleteOrder()) {
            if (e.hasUsername()) {
                jdbc.update("DELETE FROM " + e.table + " WHERE username = ?", username);
            } else {
                for (EntityDef.Field f : e.fields.values()) {
                    EntityDef parent = f.isRef() ? v.entity(f.refEntity) : null;
                    if (parent != null && parent.isRecord()) {
                        jdbc.update("DELETE FROM " + e.table + " WHERE " + f.column + " IN (SELECT id FROM " + parent.table + " WHERE username = ?)", username);
                    }
                }
            }
        }
        m.reconcile(new Ctx(username, true, store, v));
        usage.event(vk, "vertical", "CLEAR_DATA", "User data removed", username, null);
    }

    public void reconcile(String vk) {
        VerticalModule m = registry.module(vk);
        if (m != null) m.reconcile(new Ctx("system", true, store, m.definition()));
    }

    // --------------------------------------------------------- usage history

    private static final Map<String, double[]> MONEY = new HashMap<>();
    static {
        MONEY.put("financial", new double[] { 20, 1500 });
        MONEY.put("retail", new double[] { 15, 450 });
        MONEY.put("travel", new double[] { 250, 4200 });
        MONEY.put("grocery", new double[] { 25, 180 });
        MONEY.put("health", new double[] { 0, 0 });
        MONEY.put("insurance", new double[] { 40, 3500 });
        MONEY.put("telecom", new double[] { 10, 120 });
        MONEY.put("logistics", new double[] { 8, 160 });
        MONEY.put("gov", new double[] { 10, 250 });
        MONEY.put("utilities", new double[] { 30, 260 });
        MONEY.put("manufacturing", new double[] { 120, 9000 });
        MONEY.put("streaming", new double[] { 5, 15 });
        MONEY.put("realestate", new double[] { 800, 600000 });
        MONEY.put("crm", new double[] { 5000, 90000 });
        MONEY.put("events", new double[] { 18, 400 });
        MONEY.put("delivery", new double[] { 8, 70 });
        MONEY.put("wallet", new double[] { 5, 500 });
        MONEY.put("policy", new double[] { 0, 0 });
    }

    private static final double[] HOUR_CURVE = { .15, .1, .08, .08, .1, .2, .4, .7, 1.0, 1.2, 1.3, 1.3, 1.4, 1.3, 1.2, 1.2, 1.2, 1.3, 1.4, 1.4, 1.2, .9, .6, .3 };

    /** Back-fills synthetic request logs and business events so the admin charts have a story to tell. */
    public Map<String, Integer> generateUsageHistory(int days) {
        days = Math.max(1, Math.min(days, 60));
        Random rnd = new Random();
        List<String> users = knownUsers();
        int reqCount = 0, evCount = 0;
        List<Object[]> reqs = new ArrayList<>(), evs = new ArrayList<>(), visits = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        // Where the synthetic users are: (location, weight). Each user keeps one home location so the map of usage is stable.
        String[] places = { "London, England, United Kingdom", "New York, New York, United States", "Austin, Texas, United States", "Bangalore, Karnataka, India",
                "Sydney, New South Wales, Australia", "Berlin, Berlin, Germany", "Toronto, Ontario, Canada", "Singapore, Singapore, Singapore", "Sao Paulo, Sao Paulo, Brazil" };
        double[] placeWeight = { 22, 20, 14, 12, 8, 8, 6, 6, 4 };
        Map<String, String> home = new HashMap<>();
        for (String u : users) {
            double r = rnd.nextDouble() * 100, acc = 0; String chosen = places[0];
            for (int i = 0; i < places.length; i++) { acc += placeWeight[i]; if (r < acc) { chosen = places[i]; break; } }
            home.put(u, chosen);
        }
        for (int d = days - 1; d >= 0; d--) {
            LocalDate day = LocalDate.now().minusDays(d);
            double dayFactor = (day.getDayOfWeek().getValue() >= 6 ? 0.6 : 1.0) * (0.85 + 0.3 * (days - d) / days);
            for (VerticalDef v : registry.all()) {
                double weight = switch (v.key) { case "financial" -> 1.6; case "retail" -> 1.4; case "grocery" -> 1.2; case "telecom" -> 1.0;
                    case "travel" -> 0.9; case "logistics" -> 0.8; case "utilities" -> 0.7; case "insurance" -> 0.6; case "health" -> 0.7; default -> 0.5; };
                List<String[]> endpoints = endpointsFor(v);
                for (int h = 0; h < 24; h++) {
                    int n = (int) Math.round(45 * weight * dayFactor * HOUR_CURVE[h] * (0.8 + rnd.nextDouble() * 0.4));
                    for (int i = 0; i < n; i++) {
                        LocalDateTime t = day.atTime(h, rnd.nextInt(60), rnd.nextInt(60));
                        if (t.isAfter(now)) continue;
                        String[] ep = endpoints.get(rnd.nextInt(endpoints.size()));
                        int status = 200;
                        int roll = rnd.nextInt(1000);
                        if (roll < 6) status = 500; else if (roll < 20) status = 404; else if (roll < 40 && "API".equals(ep[0])) status = 400;
                        else if ("POST".equals(ep[1]) && "WEB".equals(ep[0])) status = 302;
                        int dur = (int) (25 + Math.abs(rnd.nextGaussian()) * 60 * (0.6 + weight / 2)) + (rnd.nextInt(100) < 3 ? 400 + rnd.nextInt(900) : 0);
                        String who = users.get(rnd.nextInt(users.size()));
                        reqs.add(UsageService.requestRow(t, v.key, ep[0], ep[1], ep[2], status, dur, who, 1));
                        if (rnd.nextInt(100) < 4) visits.add(new Object[] { Timestamp.valueOf(t), java.sql.Date.valueOf(t.toLocalDate()), v.key, who, null, home.get(who), ep[0], 1 });
                        if ("POST".equals(ep[1]) && status < 400 && rnd.nextInt(100) < 70) {
                            double[] range = MONEY.getOrDefault(v.key, new double[] { 10, 100 });
                            BigDecimal amount = range[1] == 0 ? null
                                    : BigDecimal.valueOf(range[0] + rnd.nextDouble() * (range[1] - range[0])).setScale(2, RoundingMode.HALF_UP);
                            String entity = ep[2].split("/").length > 3 ? ep[2].split("/")[3] : "item";
                            evs.add(UsageService.eventRow(t, v.key, entity, ep[2].contains("actions") ? "ACTION" : "CREATED",
                                    ep[2], users.get(rnd.nextInt(users.size())), amount, 1));
                            evCount++;
                        }
                        reqCount++;
                    }
                    if (reqs.size() >= 2000) { usage.insertRequests(reqs); reqs.clear(); }
                    if (evs.size() >= 2000) { usage.insertEvents(evs); evs.clear(); }
                    if (visits.size() >= 2000) { usage.insertVisits(visits); visits.clear(); }
                }
            }
        }
        if (!reqs.isEmpty()) usage.insertRequests(reqs);
        if (!evs.isEmpty()) usage.insertEvents(evs);
        if (!visits.isEmpty()) usage.insertVisits(visits);
        LOG.info("Generated {} synthetic requests and {} business events over {} days", reqCount, evCount, days);
        Map<String, Integer> out = new HashMap<>();
        out.put("requests", reqCount);
        out.put("events", evCount);
        return out;
    }

    public int purgeSynthetic() {
        return jdbc.update("DELETE FROM platform_request_log WHERE synthetic = 1") + jdbc.update("DELETE FROM platform_business_event WHERE synthetic = 1")
                + jdbc.update("DELETE FROM platform_visit WHERE synthetic = 1");
    }

    public int purgeAllUsage() {
        return jdbc.update("DELETE FROM platform_request_log") + jdbc.update("DELETE FROM platform_business_event")
                + jdbc.update("DELETE FROM platform_visit");
    }

    private List<String[]> endpointsFor(VerticalDef v) {
        List<String[]> eps = new ArrayList<>();
        if (v.builtIn) {
            String[][] fin = { { "WEB", "GET", "/home" }, { "WEB", "GET", "/account/checking-view" }, { "WEB", "GET", "/account/deposit" },
                    { "WEB", "POST", "/account/deposit" }, { "WEB", "POST", "/account/xfer-between" }, { "WEB", "GET", "/payments/history" },
                    { "WEB", "GET", "/cards" }, { "WEB", "GET", "/loans" }, { "API", "GET", "/api/v1/account" }, { "API", "POST", "/api/v1/auth" },
                    { "API", "POST", "/api/v1/transaction" }, { "WEB", "GET", "/billpay" }, { "WEB", "POST", "/payments/send" } };
            for (String[] e : fin) eps.add(e);
            return eps;
        }
        for (int i = 0; i < 4; i++) eps.add(new String[] { "WEB", "GET", "/v/" + v.key });
        for (EntityDef e : v.menuEntities()) {
            int w = e.isCatalog() ? 3 : 2;
            for (int i = 0; i < w; i++) {
                eps.add(new String[] { "WEB", "GET", "/v/" + v.key + "/" + e.key });
                eps.add(new String[] { "WEB", "GET", "/v/" + v.key + "/" + e.key + "/{id}" });
                eps.add(new String[] { "API", "GET", "/api/v1/verticals/" + v.key + "/" + e.key });
            }
            if (e.userCreatable) {
                eps.add(new String[] { "WEB", "POST", "/v/" + v.key + "/" + e.key });
                eps.add(new String[] { "API", "POST", "/api/v1/verticals/" + v.key + "/" + e.key });
                for (EntityDef.Action a : e.actions) eps.add(new String[] { "WEB", "POST", "/v/" + v.key + "/" + e.key + "/{id}/actions/" + a.key });
            }
        }
        if (v.hasBasket()) {
            eps.add(new String[] { "WEB", "POST", "/v/" + v.key + "/basket/add" });
            eps.add(new String[] { "WEB", "GET", "/v/" + v.key + "/basket" });
            eps.add(new String[] { "WEB", "POST", "/v/" + v.key + "/basket/checkout" });
        }
        return eps;
    }

    private List<String> knownUsers() {
        List<String> users = new ArrayList<>();
        try {
            users = jdbc.queryForList("SELECT username FROM users", String.class);
        } catch (Exception e) {
            LOG.debug("Could not read users for demo history: {}", e.getMessage());
        }
        if (users.size() > 60) users = new ArrayList<>(users.subList(0, 60));
        for (int i = users.size(); i < 12; i++) users.add("demo.user" + (i + 1) + "@demo.io");
        return users;
    }
}
