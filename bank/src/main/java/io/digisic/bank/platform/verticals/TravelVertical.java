package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/**
 * DigiTravel: three scenarios. Flights and Trains (choose where from and to, pick a scheduled service, book seats, check in or get an e-ticket)
 * and Holidays (destinations, hotels and packages with limited availability). All carriers, operators and services are fictional.
 */
@Component
public class TravelVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("travel", "DigiTravel", "Travel", "fa-plane", "#0b9cc2", "#065a73")
                .look("top", "travel", "travel")
                .tagline("Flights, trains, hotels and holiday packages")
                .intro("Three scenarios in one travel site: choose a flight or a train by where you are going from and to, or browse hotels and holiday packages. Seats are limited, bookings get a reference, and you can check in or cancel.")
                .highlight("Flights and Trains scenarios", "Search by from and to", "Live seat availability", "Booking references & check-in");

        v.role(new VerticalDef.Role("flights", "Flights", "fa-plane", "Choose where from and to, pick a flight and book")
                .intro("Pick a departure and an arrival city, compare scheduled flights by date, time, cabin and price, then book seats for your party, choose a meal and check in.")
                .highlight("From and to search", "Cabins and meal choice", "One way or return", "Check in online"));
        v.role(new VerticalDef.Role("trains", "Trains", "fa-train", "Choose a route, pick a train and book seats")
                .intro("Choose where you are travelling from and to, compare timetabled trains by time, class and fare, reserve seats with a seating preference and get your e-ticket.")
                .highlight("City to city routes", "Standard and First class", "Seat preferences", "E-tickets"));
        v.role(new VerticalDef.Role("holidays", "Holidays", "fa-suitcase", "Destinations, hotels and holiday packages")
                .intro("Browse destinations, hotels and packages with limited availability, book for a party of travellers and manage the booking.")
                .highlight("Destinations and offers", "Hotels and packages", "Booking references", "Cancellation"));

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
                .child("offer", "destination_id", "Offers to this destination").order("city").onlyFor("holidays"));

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
                .order("depart_date, id").onlyFor("holidays"));

        v.entity(EntityDef.record("booking", "travel_booking", "Booking", "Bookings", "fa-suitcase").view("tickets")
                .statuses("CONFIRMED", "CHECKED_IN", "COMPLETED", "CANCELLED")
                .text("booking_ref", "Reference").sys()
                .ref("offer_id", "Offer", "offer", "title").req().where("active = 1 AND seats_available > 0")
                .text("lead_passenger", "Lead passenger").req().len(120).profile("fullName")
                .intf("travelers", "Travellers").req().range(1, 9).def("1")
                .money("total", "Total").sys()
                .area("notes", "Special requests").len(400)
                .title("booking_ref").list("booking_ref", "offer_id", "travelers", "total", "status", "created_at")
                .revenue("total").createLabel("Book a trip")
                .action("checkin", "Check in", "fa-check-square-o", "primary", "CHECKED_IN", "CONFIRMED")
                .action("cancel", "Cancel booking", "fa-ban", "danger", "CANCELLED", "CONFIRMED", "CHECKED_IN")
                .adminAction("complete", "Mark completed", "fa-flag-checkered", "success", "COMPLETED", "CHECKED_IN").onlyFor("holidays"));

        journey(v, "flight", "travel_flight", "Flight", "Flights", "fa-plane", "carrier", "Airline", "flight_no", "Flight number", "cabin", "Cabin",
                new String[] { "Economy", "Premium Economy", "Business", "First" }, "from_code", "From (code)", "to_code", "To (code)");
        v.entity(EntityDef.record("flight_booking", "travel_flight_booking", "Flight booking", "Flight bookings", "fa-ticket").view("tickets")
                .statuses("CONFIRMED", "CHECKED_IN", "COMPLETED", "CANCELLED")
                .text("booking_ref", "Reference").sys()
                .ref("flight_id", "Flight", "flight", "title").req().where("active = 1 AND seats_available > 0")
                .text("lead_passenger", "Lead passenger").req().len(120).profile("fullName")
                .intf("travelers", "Passengers").req().range(1, 9).def("1")
                .select("trip", "Trip", "One way", "Return").req().def("One way")
                .select("cabin", "Cabin", "Economy", "Premium Economy", "Business", "First")
                .select("meal", "Dietary requirement", "Standard", "Vegetarian", "Vegan", "Halal", "Kosher", "Gluten free").req().def("Standard")
                .select("food", "Food on board", "None", "Snack box", "Hot meal", "Premium dining").def("None")
                .select("parking", "Airport parking", "None", "Short stay", "Long stay", "Valet").def("None")
                .intf("parking_days", "Parking days").range(0, 60).def("0")
                .intf("extra_bags", "Extra bags").range(0, 6).def("0")
                .money("fees", "Taxes and fees").sys()
                .text("card_type", "Card type").sys().len(12)
                .text("card_last4", "Card ending").sys().len(4)
                .text("auth_code", "Auth code").sys().len(12)
                .text("payment_ref", "Payment reference").sys().len(20)
                .money("total", "Total").sys()
                .area("notes", "Special requests").len(400)
                .title("booking_ref").list("booking_ref", "flight_id", "travelers", "trip", "total", "status", "created_at")
                .revenue("total").createLabel("Book a flight")
                .intro("Return fares are priced as two single fares.")
                .action("checkin", "Check in", "fa-check-square-o", "primary", "CHECKED_IN", "CONFIRMED")
                .action("cancel", "Cancel booking", "fa-ban", "danger", "CANCELLED", "CONFIRMED", "CHECKED_IN")
                .adminAction("complete", "Mark completed", "fa-flag-checkered", "success", "COMPLETED", "CHECKED_IN").onlyFor("flights"));

        journey(v, "train", "travel_train", "Train", "Trains", "fa-train", "operator", "Operator", "train_no", "Train number", "coach_class", "Class",
                new String[] { "Standard", "First" }, "from_station", "From station", "to_station", "To station");
        v.entity(EntityDef.record("train_booking", "travel_train_booking", "Train booking", "Train bookings", "fa-ticket").view("tickets")
                .statuses("CONFIRMED", "TICKETED", "COMPLETED", "CANCELLED")
                .text("booking_ref", "Reference").sys()
                .ref("train_id", "Train", "train", "title").req().where("active = 1 AND seats_available > 0")
                .text("lead_passenger", "Lead passenger").req().len(120).profile("fullName")
                .intf("travelers", "Passengers").req().range(1, 9).def("1")
                .select("trip", "Trip", "Single", "Return").req().def("Single")
                .select("coach_class", "Class", "Standard", "First")
                .select("seat_pref", "Seat preference", "No preference", "Window", "Aisle", "Table seat", "Quiet coach").req().def("No preference")
                .select("food", "Food", "None", "Cafe snack", "Hot meal at your seat", "First class dining").def("None")
                .select("parking", "Station parking", "None", "Station car park", "Long stay", "EV charging bay").def("None")
                .intf("parking_days", "Parking days").range(0, 60).def("0")
                .intf("bike_spaces", "Bicycle spaces").range(0, 6).def("0")
                .money("fees", "Booking fees").sys()
                .text("card_type", "Card type").sys().len(12)
                .text("card_last4", "Card ending").sys().len(4)
                .text("auth_code", "Auth code").sys().len(12)
                .text("payment_ref", "Payment reference").sys().len(20)
                .money("total", "Total").sys()
                .area("notes", "Special requests").len(400)
                .title("booking_ref").list("booking_ref", "train_id", "travelers", "trip", "total", "status", "created_at")
                .revenue("total").createLabel("Book a train")
                .intro("Return fares are priced as two single fares.")
                .action("ticket", "Get e-ticket", "fa-qrcode", "primary", "TICKETED", "CONFIRMED")
                .action("cancel", "Cancel booking", "fa-ban", "danger", "CANCELLED", "CONFIRMED", "TICKETED")
                .adminAction("complete", "Mark completed", "fa-flag-checkered", "success", "COMPLETED", "TICKETED").onlyFor("trains"));

        v.lookup("booking", "booking_ref", "Find a booking by reference").lookupAlso("flight_booking", "booking_ref").lookupAlso("train_booking", "booking_ref");

        v.kpi("Flights on sale", "fa-plane", "SELECT COUNT(*) FROM travel_flight WHERE active = 1 AND seats_available > 0").forRole("flights")
         .kpi("Flight seats left", "fa-users", "SELECT COALESCE(SUM(seats_available),0) FROM travel_flight WHERE active = 1").forRole("flights")
         .kpiMoney("Flights booked", "fa-money", "SELECT COALESCE(SUM(total),0) FROM travel_flight_booking WHERE status <> 'CANCELLED'").forRole("flights")
         .myKpi("My flights", "fa-plane", "SELECT COUNT(*) FROM travel_flight_booking WHERE username = ? AND status <> 'CANCELLED'").forRole("flights");
        v.kpi("Trains on sale", "fa-train", "SELECT COUNT(*) FROM travel_train WHERE active = 1 AND seats_available > 0").forRole("trains")
         .kpi("Train seats left", "fa-users", "SELECT COALESCE(SUM(seats_available),0) FROM travel_train WHERE active = 1").forRole("trains")
         .kpiMoney("Trains booked", "fa-money", "SELECT COALESCE(SUM(total),0) FROM travel_train_booking WHERE status <> 'CANCELLED'").forRole("trains")
         .myKpi("My train trips", "fa-train", "SELECT COUNT(*) FROM travel_train_booking WHERE username = ? AND status <> 'CANCELLED'").forRole("trains");
        v.kpi("Destinations", "fa-map-marker", "SELECT COUNT(*) FROM travel_destination").forRole("holidays")
         .kpi("Open offers", "fa-ticket", "SELECT COUNT(*) FROM travel_offer WHERE active = 1 AND seats_available > 0").forRole("holidays")
         .kpi("Bookings", "fa-suitcase", "SELECT COUNT(*) FROM travel_booking WHERE status <> 'CANCELLED'").forRole("holidays")
         .kpiMoney("Booked value", "fa-money", "SELECT COALESCE(SUM(total),0) FROM travel_booking WHERE status <> 'CANCELLED'").forRole("holidays")
         .myKpi("My trips", "fa-suitcase", "SELECT COUNT(*) FROM travel_booking WHERE username = ? AND status <> 'CANCELLED'").forRole("holidays");
        return v;
    }

    /** A scheduled service between two cities (flight or train): searchable by from and to, with limited seats. */
    private static void journey(VerticalDef v, String key, String table, String label, String plural, String icon,
                                String carrierCol, String carrierLabel, String numberCol, String numberLabel, String classCol, String classLabel,
                                String[] classes, String fromExtra, String fromExtraLabel, String toExtra, String toExtraLabel) {
        EntityDef e = EntityDef.catalog(key, table, label, plural, icon)
                .text("title", label).sys().len(200)
                .text("from_city", "From").req().len(80);
        e.text(fromExtra, fromExtraLabel).len(fromExtra.endsWith("code") ? 10 : 80);
        if (fromExtra.endsWith("code")) e.req();
        e.text("to_city", "To").req().len(80);
        e.text(toExtra, toExtraLabel).len(toExtra.endsWith("code") ? 10 : 80);
        if (toExtra.endsWith("code")) e.req();
        e.text(carrierCol, carrierLabel).len(80)
         .text(numberCol, numberLabel).len(20)
         .select(classCol, classLabel, classes).req()
         .date("depart_date", "Date").req()
         .text("depart_time", "Departs").req().len(8)
         .text("arrive_time", "Arrives").len(12)
         .intf("duration_min", "Duration (min)")
         .money("price", "Fare per passenger").req()
         .intf("capacity", "Capacity").req().range(0, 100000)
         .intf("seats_available", "Seats left").req().range(0, 100000)
         .area("details", "Details").len(400).hide()
         .flag("active", "Bookable").def("1")
         .title("title")
         .search("from_city", "to_city", fromExtra, toExtra, carrierCol, numberCol)
         .facets("from_city", "to_city", classCol)
         .list("from_city", "to_city", "depart_date", "depart_time", "arrive_time", carrierCol, classCol, "price", "seats_available")
         .cta("Book now", "fa-ticket", key + "_booking", key + "_id")
         .order("depart_date, depart_time")
         .onlyFor(key + "s")
         .intro("Choose where you are going from and to, then pick a " + key + " and book.");
        v.entity(e);
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if ("flight".equals(e.key) || "train".equals(e.key)) { v.put("title", title(e.key, v)); return; }
        if ("flight_booking".equals(e.key)) { bookService(c, v, "flight", "travel_flight", "flight_id", "FL-"); return; }
        if ("train_booking".equals(e.key)) { bookService(c, v, "train", "travel_train", "train_id", "TR-"); return; }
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

    /** Takes the seats on a flight or train atomically, prices the booking (cabin, extras, taxes and fees; returns cost two journeys) and issues the reference. */
    private static void bookService(Ctx c, Map<String, Object> v, String entity, String table, String fk, String prefix) {
        long id = HookUtil.l(v.get(fk));
        int pax = HookUtil.i(v.get("travelers"));
        Map<String, Object> svc = HookUtil.row(c, entity, id);
        if (svc == null) throw new PlatformException("Please choose a " + entity + ".");
        boolean flight = "flight".equals(entity);
        TripPricing.Quote q = TripPricing.quote(flight, svc, v);
        int ok = c.jdbc.update("UPDATE " + table + " SET seats_available = seats_available - ? WHERE id = ? AND seats_available >= ? AND active = 1", pax, id, pax);
        if (ok != 1) throw new PlatformException("Sorry, not enough seats left on " + svc.get("title") + ".");
        v.put(flight ? "cabin" : "coach_class", q.cabin);
        v.put("booking_ref", HookUtil.ref(prefix, 7));
        v.put("fees", HookUtil.round(q.feesTotal));
        v.put("total", HookUtil.round(q.total));
    }

    private static String title(String key, Map<String, Object> v) {
        String num = String.valueOf(v.get("flight".equals(key) ? "flight_no" : "train_no"));
        return v.get("from_city") + " to " + v.get("to_city") + " - " + ("null".equals(num) ? "" : num + " - ") + v.get("depart_date") + " " + v.get("depart_time");
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("flight_booking".equals(e.key) && "cancel".equals(a.key))
            c.jdbc.update("UPDATE travel_flight SET seats_available = seats_available + ? WHERE id = ?", rec.get("travelers"), rec.get("flight_id"));
        if ("train_booking".equals(e.key) && "cancel".equals(a.key))
            c.jdbc.update("UPDATE travel_train SET seats_available = seats_available + ? WHERE id = ?", rec.get("travelers"), rec.get("train_id"));
        if ("booking".equals(e.key) && "cancel".equals(a.key)) {
            c.jdbc.update("UPDATE travel_offer SET seats_available = seats_available + ? WHERE id = ?", rec.get("travelers"), rec.get("offer_id"));
        }
    }

    @Override
    public void reconcile(Ctx c) {
        c.jdbc.update("UPDATE travel_flight SET seats_available = capacity - COALESCE((SELECT SUM(b.travelers) FROM travel_flight_booking b "
                + "WHERE b.flight_id = travel_flight.id AND b.status <> 'CANCELLED'), 0)");
        c.jdbc.update("UPDATE travel_train SET seats_available = capacity - COALESCE((SELECT SUM(b.travelers) FROM travel_train_booking b "
                + "WHERE b.train_id = travel_train.id AND b.status <> 'CANCELLED'), 0)");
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
        seedJourneys(s);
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

    private static String clock(int minutesFromMidnight) {
        int m = ((minutesFromMidnight % 1440) + 1440) % 1440;
        return String.format("%02d:%02d", m / 60, m % 60);
    }

    /** Fictional flights and trains on well-known city pairs, in both directions. */
    private static void seedJourneys(Seeder s) {
        // from, code, to, code, minutes, base fare
        Object[][] air = {
            { "London", "LHR", "Paris", "CDG", 80, 95 }, { "London", "LHR", "Barcelona", "BCN", 135, 120 }, { "London", "LHR", "Rome", "FCO", 160, 140 },
            { "London", "LHR", "Madrid", "MAD", 150, 130 }, { "London", "LHR", "New York", "JFK", 465, 520 }, { "London", "LHR", "Dubai", "DXB", 400, 480 },
            { "London", "LHR", "Tokyo", "HND", 840, 890 }, { "Paris", "CDG", "Rome", "FCO", 125, 110 }, { "Paris", "CDG", "New York", "JFK", 505, 540 },
            { "Frankfurt", "FRA", "London", "LHR", 95, 105 }, { "Frankfurt", "FRA", "New York", "JFK", 530, 560 }, { "New York", "JFK", "Miami", "MIA", 190, 190 },
            { "New York", "JFK", "Los Angeles", "LAX", 380, 330 }, { "Los Angeles", "LAX", "Tokyo", "HND", 660, 760 }, { "Singapore", "SIN", "Tokyo", "HND", 440, 480 },
            { "Singapore", "SIN", "Sydney", "SYD", 470, 520 }, { "Dubai", "DXB", "Singapore", "SIN", 450, 500 }, { "Sydney", "SYD", "Auckland", "AKL", 195, 260 },
        };
        String[][] airlines = { { "Skyline Air", "SA" }, { "Meridian Airways", "MA" }, { "BlueJet", "BJ" } };
        for (Object[] r : air) {
            for (int dir = 0; dir < 2; dir++) {
                String fc = (String) (dir == 0 ? r[0] : r[2]), fcode = (String) (dir == 0 ? r[1] : r[3]);
                String tc = (String) (dir == 0 ? r[2] : r[0]), tcode = (String) (dir == 0 ? r[3] : r[1]);
                int dur = (Integer) r[4];
                for (int n = 0; n < 3; n++) {
                    String[] al = airlines[s.rnd.nextInt(airlines.length)];
                    int dep = (6 + s.rnd.nextInt(16)) * 60 + 5 * s.rnd.nextInt(12);
                    boolean biz = n == 2;
                    String cabin = biz ? (s.rnd.nextBoolean() ? "Business" : "Premium Economy") : "Economy";
                    double fare = ((Integer) r[5]) * (0.85 + s.rnd.nextDouble() * 0.4) * ("Business".equals(cabin) ? 2.8 : "Premium Economy".equals(cabin) ? 1.6 : 1.0);
                    int cap = s.between(60, 180);
                    java.sql.Date date = s.day(s.between(3, 60));
                    String no = al[1] + " " + (100 + s.rnd.nextInt(900));
                    s.add("flight", "title", fc + " to " + tc + " - " + no + " - " + date + " " + clock(dep), "from_city", fc, "from_code", fcode,
                            "to_city", tc, "to_code", tcode, "carrier", al[0], "flight_no", no, "cabin", cabin, "depart_date", date, "depart_time", clock(dep),
                            "arrive_time", clock(dep + dur) + (dep + dur >= 1440 ? " +1" : ""), "duration_min", dur, "price", s.money(fare),
                            "capacity", cap, "seats_available", cap, "details", cabin + " fare, 1 cabin bag included.", "active", 1);
                }
            }
        }
        // from, station, to, station, minutes, base fare
        Object[][] rail = {
            { "London", "St Pancras", "Paris", "Gare du Nord", 140, 90 }, { "Paris", "Gare du Nord", "Brussels", "Midi", 85, 55 },
            { "Brussels", "Midi", "Amsterdam", "Centraal", 115, 60 }, { "Amsterdam", "Centraal", "Berlin", "Hauptbahnhof", 375, 85 },
            { "London", "Euston", "Manchester", "Piccadilly", 125, 70 }, { "London", "King's Cross", "Edinburgh", "Waverley", 270, 95 },
            { "Madrid", "Atocha", "Barcelona", "Sants", 155, 65 }, { "Rome", "Termini", "Milan", "Centrale", 175, 70 },
            { "Milan", "Centrale", "Venice", "Santa Lucia", 150, 45 }, { "Berlin", "Hauptbahnhof", "Munich", "Hauptbahnhof", 245, 80 },
            { "Zurich", "HB", "Milan", "Centrale", 210, 75 }, { "Vienna", "Hauptbahnhof", "Prague", "Hlavni nadrazi", 240, 50 },
        };
        String[][] ops = { { "EuroRail Express", "ER" }, { "Continental Rail", "CR" }, { "InterCity Link", "IC" } };
        for (Object[] r : rail) {
            for (int dir = 0; dir < 2; dir++) {
                String fc = (String) (dir == 0 ? r[0] : r[2]), fs = (String) (dir == 0 ? r[1] : r[3]);
                String tc = (String) (dir == 0 ? r[2] : r[0]), ts = (String) (dir == 0 ? r[3] : r[1]);
                int dur = (Integer) r[4];
                for (int n = 0; n < 4; n++) {
                    String[] op = ops[s.rnd.nextInt(ops.length)];
                    int dep = (5 + s.rnd.nextInt(17)) * 60 + 5 * s.rnd.nextInt(12);
                    String cls = n % 2 == 0 ? "Standard" : "First";
                    double fare = ((Integer) r[5]) * (0.85 + s.rnd.nextDouble() * 0.35) * ("First".equals(cls) ? 1.7 : 1.0);
                    int cap = s.between(80, 400);
                    java.sql.Date date = s.day(s.between(2, 45));
                    String no = op[1] + " " + (1000 + s.rnd.nextInt(9000));
                    s.add("train", "title", fc + " to " + tc + " - " + no + " - " + date + " " + clock(dep), "from_city", fc, "from_station", fs,
                            "to_city", tc, "to_station", ts, "operator", op[0], "train_no", no, "coach_class", cls, "depart_date", date, "depart_time", clock(dep),
                            "arrive_time", clock(dep + dur) + (dep + dur >= 1440 ? " +1" : ""), "duration_min", dur, "price", s.money(fare),
                            "capacity", cap, "seats_available", cap, "details", cls + " class seat reservation included.", "active", 1);
                }
            }
        }
    }

    private static void seedJourneyBookings(Seeder s, String u) {
        String[] fst = { "CONFIRMED", "COMPLETED", "CANCELLED" }, tst = { "CONFIRMED", "TICKETED" };
        List<Map<String, Object>> flights = s.store.jdbc().queryForList("SELECT id, price FROM travel_flight WHERE seats_available > 3");
        for (int i = 0; i < fst.length && !flights.isEmpty(); i++) {
            Map<String, Object> f = s.pick(flights);
            int pax = s.between(1, 3);
            boolean ret = i == 1;
            if (!"CANCELLED".equals(fst[i])) s.store.jdbc().update("UPDATE travel_flight SET seats_available = seats_available - ? WHERE id = ?", pax, f.get("id"));
            s.add("flight_booking", "username", u, "created_at", s.minutesAgo((i + 1) * 60 * 40), "status", fst[i], "booking_ref", s.code("FL-", 7), "flight_id", f.get("id"),
                    "lead_passenger", u, "travelers", pax, "trip", ret ? "Return" : "One way", "meal", "Standard",
                    "total", s.money(HookUtil.bd(f.get("price")).multiply(BigDecimal.valueOf(pax * (ret ? 2 : 1)))));
        }
        List<Map<String, Object>> trains = s.store.jdbc().queryForList("SELECT id, price FROM travel_train WHERE seats_available > 3");
        for (int i = 0; i < tst.length && !trains.isEmpty(); i++) {
            Map<String, Object> t = s.pick(trains);
            int pax = s.between(1, 3);
            s.store.jdbc().update("UPDATE travel_train SET seats_available = seats_available - ? WHERE id = ?", pax, t.get("id"));
            s.add("train_booking", "username", u, "created_at", s.minutesAgo((i + 1) * 60 * 20), "status", tst[i], "booking_ref", s.code("TR-", 7), "train_id", t.get("id"),
                    "lead_passenger", u, "travelers", pax, "trip", "Single", "seat_pref", i == 0 ? "Window" : "No preference",
                    "total", s.money(HookUtil.bd(t.get("price")).multiply(BigDecimal.valueOf(pax))));
        }
    }

    /** Databases seeded before flights and trains existed get them (and sample bookings for known users) on the next start. */
    @Override
    public void topUp(Seeder s) {
        Integer flights = s.store.jdbc().queryForObject("SELECT COUNT(*) FROM travel_flight", Integer.class);
        if (flights != null && flights > 0) return;
        seedJourneys(s);
        for (String u : s.store.jdbc().queryForList("SELECT username FROM platform_user_demo WHERE vertical_key = 'travel'", String.class))
            seedJourneyBookings(s, u);
    }

    @Override
    public void seedUser(Seeder s, String u) {
        seedJourneyBookings(s, u);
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
