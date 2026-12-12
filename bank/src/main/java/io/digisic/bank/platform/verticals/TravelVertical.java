package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiTravel: destinations, flights, hotels and packages with limited seats, bookings, check-in and cancellation. */
@Component
public class TravelVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("travel", "DigiTravel", "Travel", "fa-plane", "#0b9cc2", "#065a73")
                .tagline("Flights, hotels and holiday packages")
                .intro("Search destinations and offers with limited availability, book for a party of travellers, check in, or cancel and free the seats.")
                .highlight("Destination & offer search", "Live seat availability", "Booking references", "Check-in & cancellation");

        v.entity(EntityDef.catalog("destination", "travel_destination", "Destination", "Destinations", "fa-map-marker")
                .text("code", "Code").req().len(10)
                .text("city", "City").req().len(80)
                .text("country", "Country").req().len(80)
                .select("region", "Region", "Europe", "Asia", "North America", "South America", "Africa", "Oceania", "Middle East").req()
                .area("description", "About").len(1000).hide()
                .text("best_season", "Best season").len(60)
                .grid().title("city").subtitle("country").badge("region")
                .search("city", "country", "code", "description").facets("region")
                .list("code", "city", "country", "region", "best_season")
                .child("offer", "destination_id", "Offers to this destination").order("city"));

        v.entity(EntityDef.catalog("offer", "travel_offer", "Offer", "Offers", "fa-ticket")
                .select("kind", "Type", "FLIGHT", "HOTEL", "PACKAGE").req()
                .text("title", "Title").req().len(160)
                .ref("destination_id", "Destination", "destination", "city").req()
                .text("origin", "Departing from").len(80)
                .text("supplier", "Supplier").len(80)
                .date("depart_date", "Departure date")
                .intf("nights", "Nights")
                .money("price", "Price per traveller").req()
                .intf("capacity", "Capacity").req().range(0, 100000)
                .intf("seats_available", "Seats left").req().range(0, 100000)
                .area("details", "Details").len(800).hide()
                .flag("active", "Bookable").def("1")
                .grid().title("title").subtitle("destination_id").badge("kind").price("price")
                .search("title", "origin", "supplier", "details").facets("kind", "destination_id")
                .list("title", "kind", "destination_id", "depart_date", "price", "seats_available")
                .cta("Book now", "fa-ticket", "booking", "offer_id")
                .order("depart_date, id"));

        v.entity(EntityDef.record("booking", "travel_booking", "Booking", "Bookings", "fa-suitcase")
                .statuses("CONFIRMED", "CHECKED_IN", "COMPLETED", "CANCELLED")
                .text("booking_ref", "Reference").sys()
                .ref("offer_id", "Offer", "offer", "title").req().where("active = 1 AND seats_available > 0")
                .text("lead_passenger", "Lead passenger").req().len(120)
                .intf("travelers", "Travellers").req().range(1, 9).def("1")
                .money("total", "Total").sys()
                .area("notes", "Special requests").len(400)
                .title("booking_ref").list("booking_ref", "offer_id", "travelers", "total", "status", "created_at")
                .revenue("total").createLabel("Book a trip")
                .action("checkin", "Check in", "fa-check-square-o", "primary", "CHECKED_IN", "CONFIRMED")
                .action("cancel", "Cancel booking", "fa-ban", "danger", "CANCELLED", "CONFIRMED", "CHECKED_IN")
                .adminAction("complete", "Mark completed", "fa-flag-checkered", "success", "COMPLETED", "CHECKED_IN"));

        v.lookup("booking", "booking_ref", "Find a booking by reference");

        v.kpi("Destinations", "fa-map-marker", "SELECT COUNT(*) FROM travel_destination")
         .kpi("Open offers", "fa-ticket", "SELECT COUNT(*) FROM travel_offer WHERE active = 1 AND seats_available > 0")
         .kpi("Bookings", "fa-suitcase", "SELECT COUNT(*) FROM travel_booking WHERE status <> 'CANCELLED'")
         .kpiMoney("Booked value", "fa-money", "SELECT COALESCE(SUM(total),0) FROM travel_booking WHERE status <> 'CANCELLED'")
         .myKpi("My trips", "fa-suitcase", "SELECT COUNT(*) FROM travel_booking WHERE username = ? AND status <> 'CANCELLED'");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if (!"booking".equals(e.key)) return;
        long offerId = HookUtil.l(v.get("offer_id"));
        int pax = HookUtil.i(v.get("travelers"));
        Map<String, Object> offer = HookUtil.row(c, "offer", offerId);
        // Atomic seat grab: succeeds only while enough seats remain.
        int ok = c.jdbc.update("UPDATE travel_offer SET seats_available = seats_available - ? WHERE id = ? AND seats_available >= ? AND active = 1",
                pax, offerId, pax);
        if (ok != 1) throw new PlatformException("Sorry, not enough seats left on '" + offer.get("title") + "'.");
        v.put("booking_ref", HookUtil.ref("DT-", 7));
        v.put("total", HookUtil.round(HookUtil.bd(offer.get("price")).multiply(BigDecimal.valueOf(pax))));
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("booking".equals(e.key) && "cancel".equals(a.key)) {
            c.jdbc.update("UPDATE travel_offer SET seats_available = seats_available + ? WHERE id = ?", rec.get("travelers"), rec.get("offer_id"));
        }
    }

    @Override
    public void reconcile(Ctx c) {
        c.jdbc.update("UPDATE travel_offer SET seats_available = capacity - COALESCE((SELECT SUM(b.travelers) FROM travel_booking b "
                + "WHERE b.offer_id = travel_offer.id AND b.status <> 'CANCELLED'), 0)");
    }

    @Override
    public void seed(Seeder s) {
        Object[][] d = {
            { "LON", "London", "United Kingdom", "Europe", "Historic capital of museums, markets and theatre.", "May - Sep" },
            { "PAR", "Paris", "France", "Europe", "Cafes, art and the Seine.", "Apr - Jun" },
            { "ROM", "Rome", "Italy", "Europe", "Ancient ruins, pasta and piazzas.", "Apr - Oct" },
            { "BCN", "Barcelona", "Spain", "Europe", "Gaudi, beaches and tapas.", "May - Oct" },
            { "TYO", "Tokyo", "Japan", "Asia", "Neon lights, temples and incredible food.", "Mar - May" },
            { "SIN", "Singapore", "Singapore", "Asia", "Garden city with hawker food and skyline.", "Feb - Apr" },
            { "BKK", "Bangkok", "Thailand", "Asia", "Street food, temples and river life.", "Nov - Feb" },
            { "NYC", "New York", "United States", "North America", "Broadway, Central Park and skyscrapers.", "Sep - Nov" },
            { "MIA", "Miami", "United States", "North America", "Beaches, art deco and nightlife.", "Dec - Apr" },
            { "CUN", "Cancun", "Mexico", "North America", "Turquoise water and Mayan ruins.", "Dec - Apr" },
            { "RIO", "Rio de Janeiro", "Brazil", "South America", "Carnival, beaches and Sugarloaf.", "Dec - Mar" },
            { "CPT", "Cape Town", "South Africa", "Africa", "Table Mountain, wine and wildlife.", "Nov - Mar" },
            { "SYD", "Sydney", "Australia", "Oceania", "Harbour, surf and the Opera House.", "Sep - Nov" },
            { "DXB", "Dubai", "United Arab Emirates", "Middle East", "Futuristic towers and desert adventures.", "Nov - Mar" },
        };
        long[] ids = new long[d.length];
        for (int i = 0; i < d.length; i++)
            ids[i] = s.add("destination", "code", d[i][0], "city", d[i][1], "country", d[i][2], "region", d[i][3], "description", d[i][4], "best_season", d[i][5]);
        String[] origins = { "London", "New York", "Singapore", "Frankfurt" };
        String[] airlines = { "Skyline Air", "Meridian Airways", "BlueJet" };
        String[] hotels = { "Grand Plaza Hotel", "Harbourview Suites", "The Courtyard Inn", "Palm Resort & Spa" };
        for (int i = 0; i < d.length; i++) {
            String city = (String) d[i][1];
            int cap = s.between(40, 220);
            s.add("offer", "kind", "FLIGHT", "title", "Return flight to " + city, "destination_id", ids[i], "origin", s.pick(List.of(origins)),
                    "supplier", s.pick(List.of(airlines)), "depart_date", s.day(s.between(14, 120)), "nights", s.between(3, 14),
                    "price", s.money(180 + s.rnd.nextInt(900)), "capacity", cap, "seats_available", cap,
                    "details", "Economy return, 1 cabin bag included.", "active", 1);
            cap = s.between(20, 80);
            s.add("offer", "kind", "HOTEL", "title", s.pick(List.of(hotels)) + ", " + city, "destination_id", ids[i], "origin", "-",
                    "supplier", "DigiTravel Stays", "depart_date", s.day(s.between(14, 120)), "nights", s.between(2, 7),
                    "price", s.money(90 + s.rnd.nextInt(320)), "capacity", cap, "seats_available", cap,
                    "details", "Breakfast included. Free cancellation up to 48 hours before check-in.", "active", 1);
            if (i % 2 == 0) {
                cap = s.between(10, 40);
                s.add("offer", "kind", "PACKAGE", "title", city + " city break (flight + hotel)", "destination_id", ids[i], "origin", s.pick(List.of(origins)),
                        "supplier", "DigiTravel Holidays", "depart_date", s.day(s.between(21, 150)), "nights", s.between(4, 10),
                        "price", s.money(550 + s.rnd.nextInt(1800)), "capacity", cap, "seats_available", cap,
                        "details", "Return flights, hotel and airport transfers.", "active", 1);
            }
        }
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> offers = s.store.jdbc().queryForList("SELECT id, price, seats_available FROM travel_offer WHERE seats_available > 3");
        String[] statuses = { "CONFIRMED", "CHECKED_IN", "COMPLETED", "CANCELLED" };
        for (int i = 0; i < statuses.length && !offers.isEmpty(); i++) {
            Map<String, Object> o = s.pick(offers);
            int pax = s.between(1, 3);
            boolean active = !"CANCELLED".equals(statuses[i]);
            if (active) s.store.jdbc().update("UPDATE travel_offer SET seats_available = seats_available - ? WHERE id = ?", pax, o.get("id"));
            s.add("booking", "username", u, "created_at", s.minutesAgo((i + 1) * 60 * 30), "status", statuses[i], "booking_ref", s.code("DT-", 7),
                    "offer_id", o.get("id"), "lead_passenger", u, "travelers", pax, "total", s.money(HookUtil.bd(o.get("price")).multiply(BigDecimal.valueOf(pax))));
        }
    }
}
