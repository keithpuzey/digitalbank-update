package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.digisic.bank.platform.PlatformException;

/**
 * Prices a flight or train booking: fare for the chosen cabin or class, optional extras (food, parking, baggage, seat reservation)
 * and taxes and fees. The booking screens (summary and payment) and the booking hook all use this one class, so the amount shown is the amount charged.
 */
public final class TripPricing {

    private TripPricing() {}

    /** A selectable option with its price. */
    public static final class Opt {
        public final String label;
        public final BigDecimal price;
        Opt(String label, double price) { this.label = label; this.price = BigDecimal.valueOf(price).setScale(2); }
        public String getLabel() { return label; }
        public BigDecimal getPrice() { return price; }
    }

    /** One priced line on the summary. */
    public static final class Line {
        public final String label;
        public final String detail;
        public final BigDecimal amount;
        Line(String label, String detail, BigDecimal amount) { this.label = label; this.detail = detail; this.amount = amount; }
        public String getLabel() { return label; }
        public String getDetail() { return detail; }
        public BigDecimal getAmount() { return amount; }
    }

    public static final class Quote {
        public final List<Line> fare = new ArrayList<>(), extras = new ArrayList<>(), fees = new ArrayList<>();
        public BigDecimal fareTotal = BigDecimal.ZERO, extrasTotal = BigDecimal.ZERO, feesTotal = BigDecimal.ZERO, total = BigDecimal.ZERO;
        public String cabin, food, parking, seat;
        public int pax, legs, parkingDays, qty;
        public boolean ret;
        public List<Line> getFare() { return fare; }
        public List<Line> getExtras() { return extras; }
        public List<Line> getFees() { return fees; }
        public BigDecimal getFareTotal() { return fareTotal; }
        public BigDecimal getExtrasTotal() { return extrasTotal; }
        public BigDecimal getFeesTotal() { return feesTotal; }
        public BigDecimal getTotal() { return total; }
    }

    // ---------------------------------------------------------------- price lists

    public static List<Opt> foods(boolean flight) {
        return flight
                ? List.of(new Opt("None", 0), new Opt("Snack box", 6.5), new Opt("Hot meal", 14), new Opt("Premium dining", 29))
                : List.of(new Opt("None", 0), new Opt("Cafe snack", 5.5), new Opt("Hot meal at your seat", 13), new Opt("First class dining", 24));
    }

    public static List<Opt> parking(boolean flight) {
        return flight
                ? List.of(new Opt("None", 0), new Opt("Short stay", 22), new Opt("Long stay", 11), new Opt("Valet", 35))
                : List.of(new Opt("None", 0), new Opt("Station car park", 14), new Opt("Long stay", 8), new Opt("EV charging bay", 18));
    }

    public static List<Opt> seats() {
        return List.of(new Opt("No preference", 0), new Opt("Window", 3), new Opt("Aisle", 3), new Opt("Table seat", 5), new Opt("Quiet coach", 0));
    }

    public static List<String> cabinNames(boolean flight) {
        return flight ? List.of("Economy", "Premium Economy", "Business", "First") : List.of("Standard", "First");
    }

    private static double mult(boolean flight, String cabin) {
        if (flight) return switch (cabin) { case "Premium Economy" -> 1.6; case "Business" -> 2.8; case "First" -> 4.0; default -> 1.0; };
        return "First".equals(cabin) ? 1.7 : 1.0;
    }

    /** Fare per passenger for every cabin, scaled from the cabin the service was listed with. */
    public static List<Opt> cabins(boolean flight, String listed, BigDecimal listedPrice) {
        List<Opt> out = new ArrayList<>();
        for (String c : cabinNames(flight)) out.add(new Opt(c, perPax(flight, listed, c, listedPrice).doubleValue()));
        return out;
    }

    private static BigDecimal perPax(boolean flight, String listed, String chosen, BigDecimal price) {
        return price.multiply(BigDecimal.valueOf(mult(flight, chosen) / mult(flight, listed))).setScale(2, java.math.RoundingMode.HALF_UP);
    }

    public static BigDecimal bagPrice(boolean flight) { return BigDecimal.valueOf(flight ? 40 : 12); }

    // ---------------------------------------------------------------- quote

    /** Prices a booking. svc is the flight or train row; in holds the booking choices (strings or numbers). */
    public static Quote quote(boolean flight, Map<String, Object> svc, Map<String, ?> in) {
        Quote q = new Quote();
        String listed = String.valueOf(svc.get(flight ? "cabin" : "coach_class"));
        String cabin = str(in.get(flight ? "cabin" : "coach_class"));
        if (cabin.isEmpty()) cabin = listed;
        if (!cabinNames(flight).contains(cabin)) throw new PlatformException("Please choose a valid " + (flight ? "cabin" : "class") + ".");
        q.pax = num(in.get("travelers"), 1);
        if (q.pax < 1 || q.pax > 9) throw new PlatformException("Please choose between 1 and 9 passengers.");
        q.ret = "Return".equals(str(in.get("trip")));
        q.legs = q.ret ? 2 : 1;
        q.cabin = cabin;
        BigDecimal pax = BigDecimal.valueOf(q.pax), legs = BigDecimal.valueOf(q.legs);

        BigDecimal each = perPax(flight, listed, cabin, (BigDecimal) toBd(svc.get("price")));
        BigDecimal fare = each.multiply(pax).multiply(legs);
        q.fare.add(new Line(cabin + " fare", q.pax + " x " + (q.ret ? "return (2 journeys)" : "one way") + " at fare each", fare));
        q.fareTotal = fare;

        Opt food = pick(foods(flight), str(in.get("food")));
        q.food = food.label;
        if (food.price.signum() > 0) q.extras.add(new Line(food.label, "Food " + (flight ? "on board" : "at your seat") + ", " + q.pax + " x " + q.legs + " journey(s)", food.price.multiply(pax).multiply(legs)));

        Opt park = pick(parking(flight), str(in.get("parking")));
        q.parking = park.label;
        q.parkingDays = park.price.signum() > 0 ? Math.max(1, Math.min(60, num(in.get("parking_days"), 1))) : 0;
        if (park.price.signum() > 0) q.extras.add(new Line((flight ? "Airport parking: " : "Station parking: ") + park.label, q.parkingDays + " day(s)", park.price.multiply(BigDecimal.valueOf(q.parkingDays))));

        q.qty = Math.max(0, Math.min(6, num(in.get(flight ? "extra_bags" : "bike_spaces"), 0)));
        if (q.qty > 0) q.extras.add(new Line(flight ? "Extra checked bag" : "Bicycle space", q.qty + " x " + q.legs + " journey(s)", bagPrice(flight).multiply(BigDecimal.valueOf(q.qty)).multiply(legs)));

        if (!flight) {
            Opt seat = pick(seats(), str(in.get("seat_pref")));
            q.seat = seat.label;
            if (seat.price.signum() > 0) q.extras.add(new Line("Seat reservation: " + seat.label, q.pax + " x " + q.legs + " journey(s)", seat.price.multiply(pax).multiply(legs)));
        }
        for (Line l : q.extras) q.extrasTotal = q.extrasTotal.add(l.amount);

        if (flight) {
            q.fees.add(new Line("Government taxes (11%)", "On the fare", fare.multiply(BigDecimal.valueOf(0.11)).setScale(2, java.math.RoundingMode.HALF_UP)));
            q.fees.add(new Line("Airport and security charges", "14.50 per passenger per journey", BigDecimal.valueOf(14.5).multiply(pax).multiply(legs).setScale(2)));
        } else {
            q.fees.add(new Line("Booking fee (3%)", "On the fare", fare.multiply(BigDecimal.valueOf(0.03)).setScale(2, java.math.RoundingMode.HALF_UP)));
            q.fees.add(new Line("Ticket handling", "1.50 per passenger per journey", BigDecimal.valueOf(1.5).multiply(pax).multiply(legs).setScale(2)));
        }
        for (Line l : q.fees) q.feesTotal = q.feesTotal.add(l.amount);
        q.total = q.fareTotal.add(q.extrasTotal).add(q.feesTotal).setScale(2, java.math.RoundingMode.HALF_UP);
        return q;
    }

    private static Opt pick(List<Opt> opts, String label) {
        if (label.isEmpty()) return opts.get(0);
        for (Opt o : opts) if (o.label.equals(label)) return o;
        throw new PlatformException("Please choose one of the listed options.");
    }

    private static Object toBd(Object o) { return o instanceof BigDecimal b ? b : new BigDecimal(String.valueOf(o)); }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o).trim(); }

    private static int num(Object o, int def) {
        if (o == null || str(o).isEmpty()) return def;
        if (o instanceof Number n) return n.intValue();
        try { return Integer.parseInt(str(o)); } catch (NumberFormatException e) { throw new PlatformException("Please enter whole numbers for quantities."); }
    }
}
