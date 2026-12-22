package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiHomes: property search, viewings and offers, with a Buyer scenario and an Estate agent scenario. All properties are fictional. */
@Component
public class RealEstateVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("realestate", "DigiHomes", "Real estate", "fa-home", "#00796b", "#00332c")
                .look("top", "homes", "storefront")
                .tagline("Find a home, book viewings and make offers")
                .intro("Property demo with two scenarios: a buyer or renter searches, books viewings and makes offers, while an estate agent manages listings, confirms viewings and decides on offers. All properties are fictional.")
                .highlight("Buyer and Estate agent scenarios", "Search by city, type and price", "Viewing requests and confirmation", "Offers accepted or rejected by the agent");

        v.role(new VerticalDef.Role("buyer", "Buyer or renter", "fa-user", "Search, view and make offers")
                .intro("Search for a property to buy or rent, request a viewing and make an offer, then follow what the agent decides.")
                .highlight("Property search and filters", "Viewing requests", "Make and withdraw offers"));
        v.role(new VerticalDef.Role("agent", "Estate agent", "fa-key", "Manage listings, viewings and offers")
                .intro("Keep listings up to date, confirm or complete viewing requests from all buyers, and accept, reject or complete offers.")
                .highlight("All buyers' viewings", "Accept or reject offers", "Complete the sale or let", "Manage listings"));

        v.entity(EntityDef.catalog("property", "re_property", "Property", "Properties", "fa-home")
                .text("name", "Listing").req().len(120)
                .select("listing_type", "For", "Sale", "Rent").req()
                .select("property_type", "Type", "House", "Flat", "Townhouse", "Bungalow", "Commercial").req()
                .text("city", "City").req().len(60)
                .intf("bedrooms", "Bedrooms").req().range(0, 20)
                .intf("bathrooms", "Bathrooms").req().range(0, 20)
                .intf("area_sqm", "Area (sq m)").range(1, 10000)
                .money("price", "Price (rent per month)").req()
                .select("listing_status", "Status", "AVAILABLE", "UNDER_OFFER", "SOLD", "LET").req().def("AVAILABLE")
                .area("description", "Description").len(400).hide()
                .grid().title("name").subtitle("city").badge("listing_type").price("price")
                .search("name", "city", "description").facets("listing_type", "property_type", "city")
                .list("name", "city", "listing_type", "property_type", "bedrooms", "price", "listing_status")
                .cta("Book a viewing", "fa-calendar-plus-o", "viewing", "property_id").ctaFor("buyer")
                .cta("Make an offer", "fa-gavel", "offer", "property_id").ctaFor("buyer")
                .adminOnlyCreate().editableBy("agent").createLabel("List a property").order("city, price"));

        v.entity(EntityDef.record("viewing", "re_viewing", "Viewing", "Viewings", "fa-calendar-check-o").view("agenda")
                .statuses("REQUESTED", "CONFIRMED", "COMPLETED", "CANCELLED")
                .ref("property_id", "Property", "property", "name").req().where("listing_status IN ('AVAILABLE','UNDER_OFFER')")
                .datetime("viewing_time", "Preferred time").req()
                .area("notes", "Notes for the agent").len(300)
                .list("username", "property_id", "viewing_time", "status").userLabel("Buyer").createdBy("buyer").viewAll("agent")
                .createLabel("Book a viewing")
                .action("cancel", "Cancel", "fa-ban", "danger", "CANCELLED", "REQUESTED", "CONFIRMED")
                .staffAction("agent", "confirm", "Confirm viewing", "fa-check", "success", "CONFIRMED", "REQUESTED")
                .staffAction("agent", "complete", "Mark as attended", "fa-check-circle", "primary", "COMPLETED", "CONFIRMED"));

        v.entity(EntityDef.record("offer", "re_offer", "Offer", "Offers", "fa-gavel").view("board")
                .statuses("SUBMITTED", "ACCEPTED", "REJECTED", "WITHDRAWN", "COMPLETED")
                .ref("property_id", "Property", "property", "name").req().where("listing_status = 'AVAILABLE'")
                .money("amount", "Your offer").req()
                .area("message", "Message to the agent").len(400)
                .list("username", "property_id", "amount", "status", "created_at").userLabel("Buyer").createdBy("buyer").viewAll("agent")
                .revenue("amount").createLabel("Make an offer")
                .action("withdraw", "Withdraw offer", "fa-undo", "warning", "WITHDRAWN", "SUBMITTED")
                .staffAction("agent", "accept", "Accept offer", "fa-check", "success", "ACCEPTED", "SUBMITTED")
                .staffAction("agent", "reject", "Reject offer", "fa-times", "danger", "REJECTED", "SUBMITTED")
                .staffAction("agent", "complete", "Complete sale or let", "fa-flag-checkered", "primary", "COMPLETED", "ACCEPTED"));

        v.kpi("For sale", "fa-home", "SELECT COUNT(*) FROM re_property WHERE listing_type = 'Sale' AND listing_status = 'AVAILABLE'").forRole("buyer")
         .kpi("To rent", "fa-key", "SELECT COUNT(*) FROM re_property WHERE listing_type = 'Rent' AND listing_status = 'AVAILABLE'").forRole("buyer")
         .myKpi("My viewings", "fa-calendar", "SELECT COUNT(*) FROM re_viewing WHERE username = ? AND status IN ('REQUESTED','CONFIRMED')").forRole("buyer")
         .myKpi("My live offers", "fa-gavel", "SELECT COUNT(*) FROM re_offer WHERE username = ? AND status IN ('SUBMITTED','ACCEPTED')").forRole("buyer");
        v.kpi("Available listings", "fa-home", "SELECT COUNT(*) FROM re_property WHERE listing_status = 'AVAILABLE'").forRole("agent")
         .kpi("Viewings to confirm", "fa-calendar-check-o", "SELECT COUNT(*) FROM re_viewing WHERE status = 'REQUESTED'").forRole("agent")
         .kpi("Offers awaiting a decision", "fa-gavel", "SELECT COUNT(*) FROM re_offer WHERE status = 'SUBMITTED'").forRole("agent")
         .kpi("Under offer", "fa-handshake-o", "SELECT COUNT(*) FROM re_property WHERE listing_status = 'UNDER_OFFER'").forRole("agent");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if ("viewing".equals(e.key)) {
            if (v.get("viewing_time") instanceof java.sql.Timestamp t && t.toLocalDateTime().isBefore(LocalDateTime.now()))
                throw new PlatformException("Please choose a time in the future.");
        } else if ("offer".equals(e.key)) {
            if (HookUtil.bd(v.get("amount")).signum() <= 0) throw new PlatformException("The offer must be more than zero.");
        }
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if (!"offer".equals(e.key)) return;
        if ("accept".equals(a.key)) {
            c.jdbc.update("UPDATE re_property SET listing_status = 'UNDER_OFFER' WHERE id = ?", rec.get("property_id"));
            c.jdbc.update("UPDATE re_offer SET status = 'REJECTED' WHERE property_id = ? AND id <> ? AND status = 'SUBMITTED'", rec.get("property_id"), rec.get("id"));
        } else if ("complete".equals(a.key)) {
            c.jdbc.update("UPDATE re_property SET listing_status = CASE WHEN listing_type = 'Rent' THEN 'LET' ELSE 'SOLD' END WHERE id = ?", rec.get("property_id"));
        }
    }

    @Override
    public void reconcile(Ctx c) {
        c.jdbc.update("UPDATE re_property SET listing_status = 'AVAILABLE' WHERE listing_status = 'UNDER_OFFER' "
                + "AND NOT EXISTS (SELECT 1 FROM re_offer o WHERE o.property_id = re_property.id AND o.status = 'ACCEPTED')");
        c.jdbc.update("UPDATE re_property SET listing_status = 'AVAILABLE' WHERE listing_status IN ('SOLD','LET') "
                + "AND NOT EXISTS (SELECT 1 FROM re_offer o WHERE o.property_id = re_property.id AND o.status = 'COMPLETED')");
    }

    @Override
    public void seed(Seeder s) {
        Object[][] p = {
            { "Victorian terrace with garden", "Sale", "House", "Manchester", 3, 2, 120, 335000, "Period features, a south-facing garden and a short walk to the tram." },
            { "Modern two-bed city flat", "Sale", "Flat", "London", 2, 1, 68, 485000, "Bright flat with a balcony, concierge and gym in the building." },
            { "Family home near the park", "Sale", "House", "Leeds", 4, 3, 165, 425000, "Large kitchen-diner, off-street parking and a quiet cul-de-sac." },
            { "Studio apartment by the harbour", "Sale", "Flat", "Bristol", 0, 1, 34, 210000, "Compact, well planned and ideal as a first home or investment." },
            { "Townhouse with roof terrace", "Sale", "Townhouse", "Edinburgh", 3, 2, 130, 520000, "Three floors, a roof terrace with views over the old town." },
            { "Two-bedroom bungalow", "Sale", "Bungalow", "Cardiff", 2, 1, 85, 295000, "Single-storey living with a generous garden and garage." },
            { "Warehouse conversion loft", "Sale", "Flat", "Manchester", 2, 2, 105, 395000, "Exposed brick, tall windows and an open-plan living space." },
            { "Detached house with double garage", "Sale", "House", "Birmingham", 5, 3, 210, 640000, "Five bedrooms, a home office and landscaped gardens." },
            { "City centre one-bed flat", "Rent", "Flat", "London", 1, 1, 46, 1850, "Furnished one bedroom, 10 minutes from the station." },
            { "Garden flat near university", "Rent", "Flat", "Leeds", 2, 1, 62, 1100, "Two double bedrooms, bills can be included." },
            { "Three-bed family rental", "Rent", "House", "Bristol", 3, 2, 110, 1750, "Pet friendly, close to good schools and parks." },
            { "Riverside apartment", "Rent", "Flat", "Edinburgh", 2, 2, 78, 1650, "Secure parking and a private balcony on the river." },
            { "Terraced house to rent", "Rent", "Townhouse", "Manchester", 3, 1, 98, 1400, "Newly decorated, with a modern kitchen and shower room." },
            { "Retail unit on the high street", "Rent", "Commercial", "Birmingham", 0, 1, 90, 2900, "Ground-floor retail space with a storage room." },
            { "Penthouse with skyline views", "Sale", "Flat", "London", 3, 3, 150, 910000, "Top-floor penthouse with wraparound terrace." },
            { "Cottage on the edge of town", "Sale", "House", "Cardiff", 2, 1, 88, 265000, "Characterful cottage with a log burner and a courtyard." },
        };
        for (Object[] r : p)
            s.add("property", "name", r[0], "listing_type", r[1], "property_type", r[2], "city", r[3], "bedrooms", r[4], "bathrooms", r[5], "area_sqm", r[6],
                    "price", s.money(((Number) r[7]).doubleValue()), "listing_status", "AVAILABLE", "description", r[8]);
        ensureMarket(s);
    }

    /** A few synthetic buyers so the agent always has viewings and offers to deal with. Safe to call repeatedly. */
    private void ensureMarket(Seeder s) {
        Integer have = s.store.jdbc().queryForObject("SELECT COUNT(*) FROM re_offer WHERE username = 'alex.morgan'", Integer.class);
        if (have != null && have > 0) return;
        List<Map<String, Object>> props = s.store.jdbc().queryForList("SELECT id, price, listing_type FROM re_property ORDER BY id");
        if (props.size() < 8) return;
        String[] buyers = { "alex.morgan", "priya.shah", "tom.reilly", "mei.lin", "sam.jordan" };
        for (int i = 0; i < buyers.length; i++) {
            Map<String, Object> p = props.get(i);
            s.add("viewing", "username", buyers[i], "created_at", s.minutesAgo(60 * 24 * (i + 1)), "status", i % 2 == 0 ? "REQUESTED" : "CONFIRMED", "property_id", p.get("id"),
                    "viewing_time", s.at(2 + i, 10 + i, 0), "notes", "Would like to see the garden and parking.");
            s.add("offer", "username", buyers[i], "created_at", s.minutesAgo(60 * 24 * i), "status", "SUBMITTED", "property_id", props.get(i + 2).get("id"),
                    "amount", s.money(HookUtil.bd(props.get(i + 2).get("price")).multiply(new BigDecimal("0.96"))), "message", "Cash buyer, ready to proceed.");
        }
        // one property already under offer and two completed, so the status mix looks real
        long up = ((Number) props.get(5).get("id")).longValue();
        s.add("offer", "username", "alex.morgan", "created_at", s.minutesAgo(60 * 24 * 6), "status", "ACCEPTED", "property_id", up,
                "amount", s.money(HookUtil.bd(props.get(5).get("price"))), "message", "Happy to go to the asking price.");
        s.store.jdbc().update("UPDATE re_property SET listing_status = 'UNDER_OFFER' WHERE id = ?", up);
        for (int k : new int[] { 9, 14 }) {
            Map<String, Object> p = props.get(k);
            s.add("offer", "username", "priya.shah", "created_at", s.minutesAgo(60 * 24 * 40), "status", "COMPLETED", "property_id", p.get("id"),
                    "amount", s.money(HookUtil.bd(p.get("price"))), "message", "Completed.");
            s.store.jdbc().update("UPDATE re_property SET listing_status = ? WHERE id = ?", "Rent".equals(p.get("listing_type")) ? "LET" : "SOLD", p.get("id"));
        }
    }

    @Override
    public void seedUser(Seeder s, String u) {
        ensureMarket(s);
        List<Map<String, Object>> props = s.store.jdbc().queryForList("SELECT id, price FROM re_property WHERE listing_status = 'AVAILABLE' ORDER BY id");
        if (props.size() < 6) return;
        s.add("viewing", "username", u, "created_at", s.minutesAgo(60 * 24 * 3), "status", "CONFIRMED", "property_id", props.get(0).get("id"), "viewing_time", s.at(3, 11, 30), "notes", "Interested in the garden.");
        s.add("viewing", "username", u, "created_at", s.minutesAgo(60 * 24), "status", "REQUESTED", "property_id", props.get(3).get("id"), "viewing_time", s.at(5, 15, 0), "notes", "");
        s.add("viewing", "username", u, "created_at", s.minutesAgo(60 * 24 * 12), "status", "COMPLETED", "property_id", props.get(4).get("id"), "viewing_time", s.at(-9, 10, 0), "notes", "Lovely light.");
        s.add("offer", "username", u, "created_at", s.minutesAgo(60 * 24 * 2), "status", "SUBMITTED", "property_id", props.get(4).get("id"),
                "amount", s.money(HookUtil.bd(props.get(4).get("price")).multiply(new BigDecimal("0.97"))), "message", "We loved the flat and can move quickly.");
    }
}
