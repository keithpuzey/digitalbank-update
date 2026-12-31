package io.digisic.bank.platform;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Demo scenario flags. A user switches a flag on for their own login (web page or API) and the demo then plays that
 * story for that user only: a declined payment, a dish that has run out, an insurer that says no. Flags are decided on
 * the server, so every client (web, Android, iOS, Windows, scripts) sees the same behaviour. Each flag expires.
 */
@Component
public class DemoFlags {

    public record Def(String vertical, String key, String label, String description) {
        public String getVertical() { return vertical; }
        public String getKey() { return key; }
        public String getLabel() { return label; }
        public String getDescription() { return description; }
    }

    public static final String UI_KEY = "ui";

    /** vertical key -> display name, in menu order. */
    public static final Map<String, String> VERTICALS = new LinkedHashMap<>();
    public static final List<Def> DEFS = new ArrayList<>();
    static {
        VERTICALS.put("retail", "DigiShop"); VERTICALS.put("delivery", "DigiDelivery"); VERTICALS.put("health", "DigiHealth");
        VERTICALS.put("events", "DigiEvents"); VERTICALS.put("realestate", "DigiHomes"); VERTICALS.put("wallet", "DigiWallet");
        VERTICALS.put(UI_KEY, "Look and accessibility (all demos)");
        DEFS.add(new Def("retail", "payment-declined", "Payment declined", "The card is refused when you press Pay now."));
        DEFS.add(new Def("retail", "out-of-stock", "Item out of stock at checkout", "Checkout stops because an item has just sold out."));
        DEFS.add(new Def("delivery", "payment-declined", "Payment declined", "The card is refused when you place the order."));
        DEFS.add(new Def("delivery", "dish-unavailable", "A dish runs out", "Placing the order fails because a dish is no longer available."));
        DEFS.add(new Def("delivery", "courier-late", "Courier is late", "The courier is assigned with an arrival time 25 minutes longer."));
        DEFS.add(new Def("delivery", "dispatch-down", "No courier available", "The courier service is down, so the order cannot be placed."));
        DEFS.add(new Def("delivery", "location-new-york", "Pretend to be in New York", "Orders are delivered in New York and the kitchen is placed nearby, whatever the device location."));
        DEFS.add(new Def("delivery", "location-london", "Pretend to be in London", "Orders are delivered in London and the kitchen is placed nearby, whatever the device location."));
        DEFS.add(new Def("delivery", "location-paris", "Pretend to be in Paris", "Orders are delivered in Paris and the kitchen is placed nearby, whatever the device location."));
        DEFS.add(new Def("delivery", "location-sydney", "Pretend to be in Sydney", "Orders are delivered in Sydney and the kitchen is placed nearby, whatever the device location."));
        DEFS.add(new Def("delivery", "location-singapore", "Pretend to be in Singapore", "Orders are delivered in Singapore and the kitchen is placed nearby, whatever the device location."));
        DEFS.add(new Def("health", "not-eligible", "Insurer says not eligible", "Booking an appointment or asking for a cost estimate is refused because no cover is found."));
        DEFS.add(new Def("health", "insurer-down", "Insurer service is down", "Booking or a cost estimate fails because the eligibility check is unavailable."));
        DEFS.add(new Def("health", "slot-taken", "Slot just taken", "Booking fails because someone else took the slot."));
        DEFS.add(new Def("health", "payment-declined", "Payment declined", "The card is refused when you pay a statement or an instalment."));
        DEFS.add(new Def("health", "coverage-lapsed", "Cover shows as lapsed", "Cost estimates fall back to the self-pay price and new statements show no insurer payment."));
        DEFS.add(new Def("realestate", "payment-declined", "Payment declined", "The card is refused when you sign a lease or pay rent."));
        DEFS.add(new Def("realestate", "screening-fails", "Screening comes back adverse", "A new rental application fails referencing, so the agent cannot approve it."));
        DEFS.add(new Def("realestate", "referencing-down", "Referencing service is down", "Applying to rent fails because the referencing service is unavailable."));
        DEFS.add(new Def("events", "payment-declined", "Payment declined", "The card is refused when you buy tickets."));
        DEFS.add(new Def("events", "sold-out", "Sold out at checkout", "Buying tickets fails because the show has just sold out."));
        DEFS.add(new Def("wallet", "identity-review", "Identity goes to manual review", "A new application waits for an administrator."));
        DEFS.add(new Def("wallet", "identity-rejected", "Identity rejected", "A new application is rejected by the identity check."));
        DEFS.add(new Def("wallet", "topup-fails", "Top-up fails", "Adding money fails."));
        DEFS.add(new Def("wallet", "payment-declined", "Payment declined", "A wallet payment is refused."));
        DEFS.add(new Def("ui", "high-contrast", "High contrast", "Black and white with bold borders and yellow links."));
        DEFS.add(new Def("ui", "large-text", "Large text", "Text about 25% bigger on every page."));
        DEFS.add(new Def("ui", "dark-mode", "Dark mode", "Light text on a dark background."));
        DEFS.add(new Def("ui", "reduced-motion", "Reduced motion", "Animations and transitions switched off."));
        DEFS.add(new Def("ui", "strong-focus", "Strong focus outline", "A thick, clearly visible outline on the focused control."));
        DEFS.add(new Def("ui", "compact", "Compact density", "Tighter spacing for more on screen."));
        DEFS.add(new Def("ui", "rtl", "Right-to-left layout", "Pages are laid out right to left, as for Arabic or Hebrew."));
        DEFS.add(new Def("ui", "no-labels", "DEFECT: form labels missing", "Field labels are removed, so screen readers and test tools cannot name the fields."));
        DEFS.add(new Def("ui", "no-alt", "DEFECT: image alt text missing", "Images lose their alt text."));
        DEFS.add(new Def("ui", "low-contrast", "DEFECT: low-contrast text", "Pale grey text on white that fails contrast checks."));
        DEFS.add(new Def("ui", "no-focus", "DEFECT: no focus outline", "Focused controls show no outline, so keyboard users lose their place."));
        DEFS.add(new Def("ui", "small-targets", "DEFECT: tiny tap targets", "Buttons and links shrink well below the recommended touch size."));
        DEFS.add(new Def("ui", "heading-order", "DEFECT: headings skip levels", "Section headings jump levels, breaking the page outline."));
        DEFS.add(new Def("ui", "no-lang", "DEFECT: page language missing", "The page no longer declares its language."));
        DEFS.add(new Def("ui", "keyboard-trap", "DEFECT: keyboard trap", "Pressing Tab always returns to the first field."));
    }

    /** Key for the flags that change how every demo web page looks and how accessible it is. */
    public static final int MAX_MINUTES = 480;

    private final JdbcTemplate jdbc;
    /** user -> "vertical/flag" -> expiry */
    private volatile Map<String, Map<String, Timestamp>> cache = new ConcurrentHashMap<>();

    public DemoFlags(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Scheduled(fixedDelay = 10000, initialDelay = 25000)
    public void reload() {
        try {
            Map<String, Map<String, Timestamp>> m = new ConcurrentHashMap<>();
            long now = System.currentTimeMillis();
            jdbc.query("SELECT username, vkey, flag_key, expires_at FROM platform_my_flag", rs -> {
                Timestamp t = rs.getTimestamp(4);
                if (t == null || t.getTime() > now) m.computeIfAbsent(rs.getString(1), k -> new ConcurrentHashMap<>()).put(rs.getString(2) + "/" + rs.getString(3), t == null ? new Timestamp(Long.MAX_VALUE) : t);
            });
            cache = m;
        } catch (Exception ignore) { /* table not there yet */ }
    }

    @Scheduled(fixedDelay = 600000, initialDelay = 120000)
    public void purgeExpired() {
        try { jdbc.update("DELETE FROM platform_my_flag WHERE expires_at < ?", Timestamp.valueOf(LocalDateTime.now())); } catch (Exception ignore) { /* not there yet */ }
    }

    /** Is the flag on for this user in this demo right now? Null users (anonymous) never have flags. */
    public boolean isOn(String user, String vertical, String key) {
        if (user == null) return false;
        Map<String, Timestamp> m = cache.get(user);
        Timestamp t = m == null ? null : m.get(vertical + "/" + key);
        return t != null && t.getTime() > System.currentTimeMillis();
    }

    /** Throws the demo's own kind of error when the flag is on. */
    public void failIf(String user, String vertical, String key, String message) {
        if (isOn(user, vertical, key)) throw new PlatformException(message);
    }

    /** Does this user have any look-and-accessibility flag on? Cheap enough to ask on every request. */
    public boolean anyUi(String user) {
        if (user == null) return false;
        Map<String, Timestamp> m = cache.get(user);
        if (m == null) return false;
        long now = System.currentTimeMillis();
        for (Map.Entry<String, Timestamp> e : m.entrySet()) if (e.getKey().startsWith(UI_KEY + "/") && e.getValue().getTime() > now) return true;
        return false;
    }

    public Timestamp expiry(String user, String vertical, String key) {
        Map<String, Timestamp> m = cache.get(user);
        Timestamp t = m == null ? null : m.get(vertical + "/" + key);
        return t != null && t.getTime() > System.currentTimeMillis() ? t : null;
    }

    /** The flags that are on for a user, as "vertical/flag" labels. */
    public List<String> active(String user) {
        List<String> out = new ArrayList<>();
        Map<String, Timestamp> m = cache.get(user);
        if (m != null) for (Map.Entry<String, Timestamp> e : m.entrySet()) if (e.getValue().getTime() > System.currentTimeMillis()) out.add(e.getKey());
        java.util.Collections.sort(out);
        return out;
    }

    public static boolean known(String vertical, String key) {
        for (Def d : DEFS) if (d.vertical.equals(vertical) && d.key.equals(key)) return true;
        return false;
    }

    /** Replaces the user's flags for one demo with exactly these. An empty set switches them all off. */
    public void set(String user, String vertical, Set<String> keys, int minutes) {
        if (!VERTICALS.containsKey(vertical)) throw new PlatformException("There are no scenario flags for '" + vertical + "'.");
        Set<String> clean = new LinkedHashSet<>();
        for (String k : keys) {
            if (!known(vertical, k)) throw new PlatformException("Unknown flag '" + k + "' for " + vertical + ".");
            clean.add(k);
        }
        Timestamp until = Timestamp.valueOf(LocalDateTime.now().plusMinutes(Math.max(5, Math.min(minutes <= 0 ? 60 : minutes, MAX_MINUTES))));
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbc.update("DELETE FROM platform_my_flag WHERE username = ? AND vkey = ?", user, vertical);
        for (String k : clean) jdbc.update("INSERT INTO platform_my_flag (username, vkey, flag_key, expires_at, updated_at) VALUES (?,?,?,?,?)", user, vertical, k, until, now);
        Map<String, Map<String, Timestamp>> copy = new ConcurrentHashMap<>(cache);
        Map<String, Timestamp> mine = new ConcurrentHashMap<>(copy.getOrDefault(user, Map.of()));
        mine.keySet().removeIf(s -> s.startsWith(vertical + "/"));
        for (String k : clean) mine.put(vertical + "/" + k, until);
        if (mine.isEmpty()) copy.remove(user); else copy.put(user, mine);
        cache = copy;
    }

    public void clear(String user) {
        jdbc.update("DELETE FROM platform_my_flag WHERE username = ?", user);
        Map<String, Map<String, Timestamp>> copy = new ConcurrentHashMap<>(cache);
        copy.remove(user);
        cache = copy;
    }
}
