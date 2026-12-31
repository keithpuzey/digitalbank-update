package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiEvents: shows with limited tickets, a flash sale that sells out, ticket orders paid through the external payment service. */
@Component
public class EventsVertical implements VerticalModule {

    @Autowired private ExternalServices ext;
    @Autowired private DemoFlags flags;

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("events", "DigiEvents", "Live events and ticketing", "fa-ticket", "#d6336c", "#5c1233")
                .look("top", "events", "storefront")
                .tagline("Concerts, comedy and sport, with tickets that sell out")
                .intro("Browse shows, pick your tickets and pay. A flash-sale show has very few tickets, so many people buying at once is a real test of stock control and of the payment service behind it.")
                .highlight("Flash sale with limited tickets", "Per-order ticket limit", "Payment through an external service", "Cancel and refund");

        v.entity(EntityDef.catalog("show", "events_show", "Show", "Shows", "fa-music")
                .text("title", "Show").req().len(140)
                .text("performer", "Performer").len(100)
                .select("category", "Category", "Concert", "Comedy", "Theatre", "Sport", "Festival").req()
                .text("venue", "Venue").req().len(100)
                .text("city", "City").req().len(60)
                .date("show_date", "Date").req()
                .text("show_time", "Doors").len(10)
                .money("price", "Ticket price").req()
                .intf("tickets_available", "Tickets left").req().range(0, 100000)
                .intf("per_order_limit", "Max per order").req().range(1, 20).def("6")
                .flag("on_sale", "On sale").def("1")
                .area("description", "About").len(400).hide()
                .grid().title("title").subtitle("venue").badge("category").price("price")
                .search("title", "performer", "venue", "city").facets("category", "city")
                .list("title", "venue", "city", "show_date", "price", "tickets_available").order("show_date, title"));

        v.entity(EntityDef.record("ticket_order", "events_ticket_order", "Ticket order", "Ticket orders", "fa-ticket").view("tickets")
                .statuses("PAID", "CHECKED_IN", "CANCELLED")
                .ref("show_id", "Show", "show", "title").req().where("on_sale = 1 AND tickets_available > 0")
                .intf("qty", "Tickets").req().range(1, 20).def("2")
                .text("buyer_name", "Name on the tickets").req().len(100).profile("fullName")
                .money("unit_price", "Price each").sys()
                .money("total", "Total").sys()
                .text("seats", "Seats").sys().len(80)
                .text("auth_code", "Payment authorisation").sys().len(30)
                .list("id", "created_at", "show_id", "qty", "total", "status")
                .revenue("total").createLabel("Buy tickets")
                .action("cancel", "Cancel and refund", "fa-ban", "danger", "CANCELLED", "PAID")
                .adminAction("checkin", "Check in at the door", "fa-check", "success", "CHECKED_IN", "PAID"));

        v.kpi("Shows on sale", "fa-music", "SELECT COUNT(*) FROM events_show WHERE on_sale = 1 AND tickets_available > 0")
         .kpi("Tickets left", "fa-ticket", "SELECT COALESCE(SUM(tickets_available),0) FROM events_show WHERE on_sale = 1")
         .kpi("Sold out", "fa-fire", "SELECT COUNT(*) FROM events_show WHERE tickets_available = 0")
         .kpiMoney("Ticket sales", "fa-money", "SELECT COALESCE(SUM(total),0) FROM events_ticket_order WHERE status <> 'CANCELLED'")
         .myKpi("My orders", "fa-ticket", "SELECT COUNT(*) FROM events_ticket_order WHERE username = ?");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if (!"ticket_order".equals(e.key)) return;
        flags.failIf(c.username, "events", "sold-out", "Sorry, this show has just sold out.");
        long showId = HookUtil.l(v.get("show_id"));
        int qty = HookUtil.i(v.get("qty"));
        Map<String, Object> show = HookUtil.row(c, "show", showId);
        if (show == null) throw new PlatformException("Please choose a show.");
        if (HookUtil.i(show.get("on_sale")) != 1) throw new PlatformException("Tickets for this show are not on sale.");
        int limit = HookUtil.i(show.get("per_order_limit"));
        if (qty < 1 || qty > limit) throw new PlatformException("You can buy 1 to " + limit + " tickets per order.");
        // Atomic grab: only one buyer can take the last tickets.
        int got = c.jdbc.update("UPDATE events_show SET tickets_available = tickets_available - ? WHERE id = ? AND tickets_available >= ?", qty, showId, qty);
        if (got != 1) throw new PlatformException("Sorry, there are not enough tickets left for that show.");
        BigDecimal price = HookUtil.bd(show.get("price"));
        BigDecimal total = HookUtil.round(price.multiply(BigDecimal.valueOf(qty)));
        // The whole create runs in one transaction: a declined or unavailable payment rolls the ticket grab back.
        String auth = ext.authorizePayment("events", "EVT-" + showId + "-" + c.username + "-" + System.currentTimeMillis(), total, c.username);
        int start = 1 + Math.abs((showId + "-" + System.nanoTime()).hashCode()) % 180;
        v.put("unit_price", price);
        v.put("total", total);
        v.put("auth_code", auth);
        v.put("seats", "Block " + (char) ('A' + start % 6) + ", seats " + start + "-" + (start + qty - 1));
        v.put("status", "PAID");
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("ticket_order".equals(e.key) && "cancel".equals(a.key)) {
            c.jdbc.update("UPDATE events_show SET tickets_available = tickets_available + ? WHERE id = ?", rec.get("qty"), rec.get("show_id"));
            ext.refundPayment("events", "EVT-" + rec.get("id"), HookUtil.bd(rec.get("total")), String.valueOf(rec.get("username")));
        }
    }

    @Override
    public void reconcile(Ctx c) { /* ticket counts are decremented atomically; nothing to rebuild */ }

    @Override
    public void seed(Seeder s) {
        Object[][] p = {
            { "Neon Harbour - Live in Concert", "Neon Harbour", "Concert", "Aurora Arena", "Metro City", 12, "19:00", 79.00, 1800, 8, "Synth-pop favourites on the Harbour Lights tour." },
            { "Skyline Sessions: Mara Quinn", "Mara Quinn", "Concert", "The Glasshouse", "Metro City", 20, "20:00", 54.50, 600, 6, "An intimate acoustic night." },
            { "Laugh Factory Live", "Dev Patel-Ross", "Comedy", "Comedy Cellar 9", "Riverton", 9, "20:30", 32.00, 220, 6, "An evening of stand-up from rising names." },
            { "The Lantern Keeper", "Riverton Players", "Theatre", "Grand Royal Theatre", "Riverton", 16, "19:30", 65.00, 540, 8, "A new play about a lighthouse and a secret." },
            { "City Rovers v Harbour United", "City Rovers", "Sport", "Rovers Park", "Metro City", 7, "15:00", 41.00, 9000, 10, "League derby day." },
            { "Sunfield Festival - Day Pass", "Various artists", "Festival", "Sunfield Meadow", "Lakeside", 35, "11:00", 112.00, 5000, 8, "Three stages, one long summer day." },
            { "Midnight Echoes: FLASH SALE", "Midnight Echoes", "Concert", "Aurora Arena", "Metro City", 5, "19:30", 95.00, 40, 4, "Final-date tickets released today only. Very limited." },
            { "Jazz at the Wharf", "The Wharf Quartet", "Concert", "Wharf Hall", "Lakeside", 14, "19:00", 38.00, 300, 6, "Classic jazz by the water." },
            { "Stand-up Showcase", "Five new comics", "Comedy", "Comedy Cellar 9", "Riverton", 11, "19:00", 18.00, 150, 6, "Cheap seats, big laughs." },
            { "Winter Ballet Gala", "Metro Ballet", "Theatre", "Grand Royal Theatre", "Metro City", 28, "18:30", 72.00, 420, 6, "A seasonal favourite." },
        };
        for (Object[] r : p)
            s.add("show", "title", r[0], "performer", r[1], "category", r[2], "venue", r[3], "city", r[4], "show_date", s.day((Integer) r[5]), "show_time", r[6],
                    "price", s.money((Double) r[7]), "tickets_available", r[8], "per_order_limit", r[9], "on_sale", 1, "description", r[10]);
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> shows = s.store.jdbc().queryForList("SELECT id, price FROM events_show WHERE tickets_available > 50");
        if (shows.isEmpty()) return;
        String[] statuses = { "PAID", "CHECKED_IN", "CANCELLED" };
        for (int i = 0; i < statuses.length; i++) {
            Map<String, Object> sh = s.pick(shows);
            int qty = s.between(1, 4);
            BigDecimal price = HookUtil.bd(sh.get("price"));
            s.add("ticket_order", "username", u, "created_at", s.minutesAgo((i + 1) * 60 * 24 * 3), "status", statuses[i], "show_id", sh.get("id"), "qty", qty,
                    "unit_price", price, "total", s.money(price.multiply(BigDecimal.valueOf(qty))), "buyer_name", u, "seats", "Block B, seats 20-" + (19 + qty), "auth_code", "A" + s.between(100000, 999999));
        }
    }
}
