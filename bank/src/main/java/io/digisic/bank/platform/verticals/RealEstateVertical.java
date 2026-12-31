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

    @org.springframework.beans.factory.annotation.Autowired private ExternalServices ext;
    @org.springframework.beans.factory.annotation.Autowired private DemoFlags flags;

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("realestate", "DigiHomes", "Real estate", "fa-home", "#00796b", "#00332c")
                .look("top", "homes", "storefront")
                .tagline("Find a home, book viewings, make offers or rent")
                .intro("Property demo with two scenarios: a buyer or renter searches, books viewings, makes offers or applies to rent, while an estate agent manages listings, confirms viewings, decides on offers and runs the rental flow from application to lease. All properties are fictional.")
                .highlight("Buyer and Estate agent scenarios", "Search by city, type and price", "Viewing requests and confirmation", "Offers accepted or rejected by the agent", "Rental flow: application, screening, lease, rent payments");

        v.role(new VerticalDef.Role("buyer", "Buyer or renter", "fa-user", "Search, view and make offers")
                .intro("Search for a property to buy or rent, request a viewing and make an offer, then follow what the agent decides.")
                .highlight("Property search and filters", "Viewing requests", "Make and withdraw offers", "Apply to rent, sign the lease, pay rent"));
        v.role(new VerticalDef.Role("agent", "Estate agent", "fa-key", "Manage listings, viewings and offers")
                .intro("Keep listings up to date, confirm or complete viewing requests from all buyers, and accept, reject or complete offers.")
                .highlight("All buyers' viewings", "Accept or reject offers", "Complete the sale or let", "Screen and decide on rental applications", "Manage leases and rent", "Manage listings"));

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
                .cta("Apply to rent", "fa-key", "rental_application", "property_id").ctaFor("buyer")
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


        v.entity(EntityDef.record("rental_application", "re_rental_application", "Rental application", "Rental applications", "fa-file-text-o")
                .statuses("SUBMITTED", "REFERENCING", "APPROVED", "DECLINED", "WITHDRAWN", "LEASED")
                .ref("property_id", "Property to rent", "property", "name").req().where("listing_type = 'Rent' AND listing_status = 'AVAILABLE'")
                .date("move_in", "Move-in date").req()
                .intf("term_months", "Tenancy length (months)").req().range(6, 36).def("12")
                .intf("occupants", "Occupants").req().range(1, 10).def("1")
                .money("monthly_income", "Monthly income (before tax)").req()
                .text("employer", "Employer").len(100)
                .select("has_pets", "Pets", "No", "Yes").def("No")
                .area("message", "About you").len(400)
                .money("rent", "Monthly rent").sys()
                .dec("affordability", "Income to rent").sys()
                .intf("credit_score", "Credit score").sys()
                .text("screening", "Screening").sys().len(20)
                .text("decision_note", "Decision note").sys().len(200)
                .list("username", "property_id", "move_in", "monthly_income", "screening", "status", "created_at").userLabel("Applicant").createdBy("buyer").viewAll("agent")
                .createLabel("Apply to rent")
                .action("withdraw", "Withdraw application", "fa-undo", "warning", "WITHDRAWN", "SUBMITTED", "REFERENCING")
                .staffAction("agent", "reference", "Start referencing", "fa-search", "primary", "REFERENCING", "SUBMITTED")
                .staffAction("agent", "approve", "Approve and offer lease", "fa-check", "success", "APPROVED", "SUBMITTED", "REFERENCING")
                .staffAction("agent", "decline", "Decline", "fa-times", "danger", "DECLINED", "SUBMITTED", "REFERENCING"));

        v.entity(EntityDef.record("lease", "re_lease", "Lease", "Leases", "fa-file-text").view("cards")
                .statuses("PENDING_SIGNATURE", "ACTIVE", "ENDED", "CANCELLED")
                .text("lease_no", "Lease no.").sys().len(20)
                .ref("property_id", "Property", "property", "name").sys()
                .date("start_date", "Start date")
                .intf("term_months", "Term (months)")
                .money("monthly_rent", "Monthly rent")
                .money("deposit", "Deposit")
                .date("signed_on", "Signed on")
                .intf("application_id", "Application").sys().hide()
                .title("lease_no").list("username", "lease_no", "property_id", "start_date", "monthly_rent", "deposit", "status")
                .systemOnly().userLabel("Tenant").viewAll("agent").revenue("deposit")
                .action("sign", "Sign lease and pay deposit", "fa-pencil", "success", "ACTIVE", "PENDING_SIGNATURE")
                .action("cancel", "Decline lease", "fa-ban", "danger", "CANCELLED", "PENDING_SIGNATURE")
                .staffAction("agent", "end", "End tenancy and refund deposit", "fa-sign-out", "warning", "ENDED", "ACTIVE"));

        v.entity(EntityDef.record("rent_payment", "re_rent_payment", "Rent payment", "Rent payments", "fa-money").view("agenda")
                .statuses("DUE", "PAID", "LATE", "CANCELLED")
                .ref("lease_id", "Lease", "lease", "lease_no").sys()
                .date("due_on", "Due on")
                .money("amount", "Amount")
                .date("paid_on", "Paid on")
                .text("auth_code", "Authorisation").sys().len(40)
                .list("username", "lease_id", "due_on", "amount", "status", "paid_on").systemOnly().userLabel("Tenant").viewAll("agent")
                .action("pay", "Pay rent", "fa-credit-card", "success", "PAID", "DUE", "LATE")
                .staffAction("agent", "late", "Mark late (adds 5% fee)", "fa-clock-o", "warning", "LATE", "DUE"));

        v.kpi("For sale", "fa-home", "SELECT COUNT(*) FROM re_property WHERE listing_type = 'Sale' AND listing_status = 'AVAILABLE'").forRole("buyer")
         .kpi("To rent", "fa-key", "SELECT COUNT(*) FROM re_property WHERE listing_type = 'Rent' AND listing_status = 'AVAILABLE'").forRole("buyer")
         .myKpi("My viewings", "fa-calendar", "SELECT COUNT(*) FROM re_viewing WHERE username = ? AND status IN ('REQUESTED','CONFIRMED')").forRole("buyer")
         .myKpi("My live offers", "fa-gavel", "SELECT COUNT(*) FROM re_offer WHERE username = ? AND status IN ('SUBMITTED','ACCEPTED')").forRole("buyer")
         .myKpi("My rental applications", "fa-file-text-o", "SELECT COUNT(*) FROM re_rental_application WHERE username = ? AND status IN ('SUBMITTED','REFERENCING','APPROVED')").forRole("buyer")
         .myKpiMoney("Rent to pay", "fa-money", "SELECT COALESCE(SUM(amount), 0) FROM re_rent_payment WHERE username = ? AND status IN ('DUE','LATE')").forRole("buyer");
        v.kpi("Available listings", "fa-home", "SELECT COUNT(*) FROM re_property WHERE listing_status = 'AVAILABLE'").forRole("agent")
         .kpi("Viewings to confirm", "fa-calendar-check-o", "SELECT COUNT(*) FROM re_viewing WHERE status = 'REQUESTED'").forRole("agent")
         .kpi("Offers awaiting a decision", "fa-gavel", "SELECT COUNT(*) FROM re_offer WHERE status = 'SUBMITTED'").forRole("agent")
         .kpi("Under offer", "fa-handshake-o", "SELECT COUNT(*) FROM re_property WHERE listing_status = 'UNDER_OFFER'").forRole("agent")
         .kpi("Applications to review", "fa-file-text-o", "SELECT COUNT(*) FROM re_rental_application WHERE status IN ('SUBMITTED','REFERENCING')").forRole("agent")
         .kpi("Active leases", "fa-file-text", "SELECT COUNT(*) FROM re_lease WHERE status = 'ACTIVE'").forRole("agent")
         .kpiMoney("Rent outstanding", "fa-money", "SELECT COALESCE(SUM(amount), 0) FROM re_rent_payment WHERE status IN ('DUE','LATE')").forRole("agent");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if ("viewing".equals(e.key)) {
            if (v.get("viewing_time") instanceof java.sql.Timestamp t && t.toLocalDateTime().isBefore(LocalDateTime.now()))
                throw new PlatformException("Please choose a time in the future.");
        } else if ("offer".equals(e.key)) {
            if (HookUtil.bd(v.get("amount")).signum() <= 0) throw new PlatformException("The offer must be more than zero.");
        } else if ("rental_application".equals(e.key)) {
            screenApplication(c, v);
        }
    }

    /** Affordability and referencing check done when a renter applies: income to rent, a synthetic credit score and the identity service. */
    private void screenApplication(Ctx c, Map<String, Object> v) {
        Map<String, Object> prop = HookUtil.row(c, "property", HookUtil.l(v.get("property_id")));
        if (prop == null) throw new PlatformException("That property could not be found.");
        if (!"Rent".equals(prop.get("listing_type"))) throw new PlatformException("This property is for sale. Use Make an offer instead.");
        if (!"AVAILABLE".equals(prop.get("listing_status"))) throw new PlatformException("This property is no longer available to rent.");
        if (v.get("move_in") instanceof java.sql.Date d && d.toLocalDate().isBefore(java.time.LocalDate.now()))
            throw new PlatformException("Please choose a move-in date in the future.");
        BigDecimal income = HookUtil.bd(v.get("monthly_income"));
        if (income.signum() <= 0) throw new PlatformException("Please enter your monthly income.");
        BigDecimal rent = HookUtil.bd(prop.get("price"));
        BigDecimal ratio = income.divide(rent, 2, java.math.RoundingMode.HALF_UP);
        int credit = 580 + Math.abs(c.username.hashCode()) % 241;
        String screening = ratio.compareTo(new BigDecimal("3")) >= 0 && credit >= 600 ? "PASS" : ratio.compareTo(new BigDecimal("2.5")) >= 0 ? "REFER" : "FAIL";
        String note = "";
        if (!c.admin) {
            flags.failIf(c.username, "realestate", "referencing-down", "The referencing service is not available right now. Please try again in a moment.");
            Map<String, Object> id = ext.verifyIdentity("realestate", c.username, c.username);
            String st = String.valueOf(id.get("status"));
            if ("REJECTED".equals(st)) { screening = "FAIL"; note = "Identity check failed."; }
            else if ("MANUAL_REVIEW".equals(st) && "PASS".equals(screening)) { screening = "REFER"; note = "Identity needs a second look."; }
            if (flags.isOn(c.username, "realestate", "screening-fails")) { screening = "FAIL"; note = "Scenario flag: adverse referencing result."; }
        }
        if (note.isEmpty()) note = "PASS".equals(screening) ? "Income and credit meet the guidelines." : "REFER".equals(screening) ? "Borderline: agent to review references." : "Income is too low for this rent.";
        v.put("rent", rent); v.put("affordability", ratio); v.put("credit_score", credit); v.put("screening", screening); v.put("decision_note", note);
    }

    @Override
    public void beforeAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a, Map<String, Object> sets) {
        String user = String.valueOf(rec.get("username"));
        if ("rental_application".equals(e.key) && "approve".equals(a.key)) {
            if ("FAIL".equals(String.valueOf(rec.get("screening"))))
                throw new PlatformException("This application failed screening (" + rec.get("decision_note") + ") so a lease cannot be offered. Decline it instead.");
            Integer taken = c.jdbc.queryForObject("SELECT COUNT(*) FROM re_lease WHERE property_id = ? AND status IN ('PENDING_SIGNATURE','ACTIVE')", Integer.class, rec.get("property_id"));
            if (taken != null && taken > 0) throw new PlatformException("A lease has already been offered or signed for this property.");
            sets.put("decision_note", "Approved by " + c.username + ".");
        } else if ("rental_application".equals(e.key) && "decline".equals(a.key)) {
            sets.put("decision_note", "Declined by " + c.username + ".");
        } else if ("lease".equals(e.key) && "sign".equals(a.key)) {
            BigDecimal due = HookUtil.bd(rec.get("deposit")).add(HookUtil.bd(rec.get("monthly_rent")));
            ext.authorizePayment("realestate", String.valueOf(rec.get("lease_no")), due, user);
            sets.put("signed_on", java.sql.Date.valueOf(java.time.LocalDate.now()));
        } else if ("rent_payment".equals(e.key) && "pay".equals(a.key)) {
            Object lease = rec.get("lease_id");
            Integer earlier = c.jdbc.queryForObject("SELECT COUNT(*) FROM re_rent_payment WHERE lease_id = ? AND status IN ('DUE','LATE') AND due_on < ?", Integer.class, lease, rec.get("due_on"));
            if (earlier != null && earlier > 0) throw new PlatformException("An earlier month is still unpaid. Please pay that one first.");
            String code = ext.authorizePayment("realestate", "RENT-" + rec.get("id"), HookUtil.bd(rec.get("amount")), user);
            sets.put("paid_on", java.sql.Date.valueOf(java.time.LocalDate.now())); sets.put("auth_code", code);
        } else if ("rent_payment".equals(e.key) && "late".equals(a.key)) {
            sets.put("amount", HookUtil.round(HookUtil.bd(rec.get("amount")).multiply(new BigDecimal("1.05"))));
        } else if ("lease".equals(e.key) && "end".equals(a.key)) {
            ext.refundPayment("realestate", String.valueOf(rec.get("lease_no")), HookUtil.bd(rec.get("deposit")), user);
        }
    }


    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("rental_application".equals(e.key) && "approve".equals(a.key)) { offerLease(c, rec); return; }
        if ("lease".equals(e.key)) { leaseChanged(c, rec, a); return; }
        if (!"offer".equals(e.key)) return;
        if ("accept".equals(a.key)) {
            c.jdbc.update("UPDATE re_property SET listing_status = 'UNDER_OFFER' WHERE id = ?", rec.get("property_id"));
            c.jdbc.update("UPDATE re_offer SET status = 'REJECTED' WHERE property_id = ? AND id <> ? AND status = 'SUBMITTED'", rec.get("property_id"), rec.get("id"));
        } else if ("complete".equals(a.key)) {
            c.jdbc.update("UPDATE re_property SET listing_status = CASE WHEN listing_type = 'Rent' THEN 'LET' ELSE 'SOLD' END WHERE id = ?", rec.get("property_id"));
        }
    }

    /** Approving an application creates the lease for the renter to sign and holds the property. */
    private void offerLease(Ctx c, Map<String, Object> app) {
        BigDecimal rent = HookUtil.bd(app.get("rent"));
        if (rent.signum() == 0) rent = HookUtil.bd(HookUtil.row(c, "property", HookUtil.l(app.get("property_id"))).get("price"));
        BigDecimal deposit = HookUtil.round(rent.multiply(new BigDecimal("12")).multiply(new BigDecimal("5")).divide(new BigDecimal("52"), 2, java.math.RoundingMode.HALF_UP));
        Map<String, Object> lease = new java.util.LinkedHashMap<>();
        lease.put("username", app.get("username")); lease.put("property_id", app.get("property_id")); lease.put("lease_no", HookUtil.ref("LS-", 6));
        lease.put("application_id", app.get("id")); lease.put("start_date", app.get("move_in")); lease.put("term_months", HookUtil.i(app.get("term_months")) == 0 ? 12 : HookUtil.i(app.get("term_months")));
        lease.put("monthly_rent", rent); lease.put("deposit", deposit); lease.put("status", "PENDING_SIGNATURE");
        c.store.insert(c.vertical.entity("lease"), lease);
        c.jdbc.update("UPDATE re_property SET listing_status = 'UNDER_OFFER' WHERE id = ?", app.get("property_id"));
    }

    private void leaseChanged(Ctx c, Map<String, Object> lease, EntityDef.Action a) {
        long prop = HookUtil.l(lease.get("property_id"));
        if ("sign".equals(a.key)) {
            c.jdbc.update("UPDATE re_property SET listing_status = 'LET' WHERE id = ?", prop);
            if (lease.get("application_id") != null) c.jdbc.update("UPDATE re_rental_application SET status = 'LEASED' WHERE id = ?", lease.get("application_id"));
            c.jdbc.update("UPDATE re_rental_application SET status = 'DECLINED', decision_note = 'Property let to another applicant.' WHERE property_id = ? AND status IN ('SUBMITTED','REFERENCING','APPROVED') AND id <> ?",
                    prop, lease.get("application_id") == null ? -1L : lease.get("application_id"));
            Integer have = c.jdbc.queryForObject("SELECT COUNT(*) FROM re_rent_payment WHERE lease_id = ?", Integer.class, lease.get("id"));
            if (have == null || have == 0) scheduleRent(c.store, c.vertical, lease);
        } else if ("cancel".equals(a.key) || "end".equals(a.key)) {
            c.jdbc.update("UPDATE re_property SET listing_status = 'AVAILABLE' WHERE id = ? AND listing_status IN ('UNDER_OFFER','LET')", prop);
            if ("cancel".equals(a.key) && lease.get("application_id") != null)
                c.jdbc.update("UPDATE re_rental_application SET status = 'WITHDRAWN', decision_note = 'Lease declined by the applicant.' WHERE id = ?", lease.get("application_id"));
            if ("end".equals(a.key)) c.jdbc.update("UPDATE re_rent_payment SET status = 'CANCELLED' WHERE lease_id = ? AND status = 'DUE' AND due_on > ?",
                    lease.get("id"), java.sql.Date.valueOf(java.time.LocalDate.now()));
        }
    }

    /** First month paid at signing, then up to eleven further monthly payments. */
    private static void scheduleRent(EntityStore store, VerticalDef vd, Map<String, Object> lease) {
        java.time.LocalDate start = lease.get("start_date") instanceof java.sql.Date d ? d.toLocalDate() : java.time.LocalDate.now();
        int term = Math.min(12, Math.max(1, HookUtil.i(lease.get("term_months"))));
        for (int m = 0; m < term; m++) {
            Map<String, Object> p = new java.util.LinkedHashMap<>();
            p.put("username", lease.get("username")); p.put("lease_id", lease.get("id")); p.put("amount", lease.get("monthly_rent"));
            p.put("due_on", java.sql.Date.valueOf(start.plusMonths(m)));
            if (m == 0) { p.put("status", "PAID"); p.put("paid_on", java.sql.Date.valueOf(java.time.LocalDate.now())); } else p.put("status", "DUE");
            store.insert(vd.entity("rent_payment"), p);
        }
    }

    @Override
    public void reconcile(Ctx c) {
        c.jdbc.update("UPDATE re_property SET listing_status = 'AVAILABLE' WHERE listing_status = 'UNDER_OFFER' "
                + "AND NOT EXISTS (SELECT 1 FROM re_offer o WHERE o.property_id = re_property.id AND o.status = 'ACCEPTED') "
                + "AND NOT EXISTS (SELECT 1 FROM re_lease l WHERE l.property_id = re_property.id AND l.status = 'PENDING_SIGNATURE')");
        c.jdbc.update("UPDATE re_property SET listing_status = 'AVAILABLE' WHERE listing_status IN ('SOLD','LET') "
                + "AND NOT EXISTS (SELECT 1 FROM re_offer o WHERE o.property_id = re_property.id AND o.status = 'COMPLETED') "
                + "AND NOT EXISTS (SELECT 1 FROM re_lease l WHERE l.property_id = re_property.id AND l.status = 'ACTIVE')");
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
        ensureRentals(s);
    }

    @Override
    public void topUp(Seeder s) { ensureRentals(s); }

    /** Synthetic applicants and one tenant with a live lease, so the agent always has rental work. Safe to call repeatedly. */
    private void ensureRentals(Seeder s) {
        Integer have = s.store.jdbc().queryForObject("SELECT COUNT(*) FROM re_rental_application WHERE username = 'alex.morgan'", Integer.class);
        if (have != null && have > 0) return;
        List<Map<String, Object>> rent = s.store.jdbc().queryForList("SELECT id, price FROM re_property WHERE listing_type = 'Rent' AND listing_status = 'AVAILABLE' ORDER BY id");
        if (rent.size() < 4) return;
        String[] who = { "alex.morgan", "priya.shah", "sam.jordan" };
        double[] income = { 5600, 4300, 2400 };
        String[] st = { "SUBMITTED", "REFERENCING", "SUBMITTED" };
        for (int i = 0; i < who.length; i++) {
            BigDecimal r = HookUtil.bd(rent.get(i).get("price"));
            BigDecimal ratio = s.money(income[i]).divide(r, 2, java.math.RoundingMode.HALF_UP);
            String scr = ratio.compareTo(new BigDecimal("3")) >= 0 ? "PASS" : ratio.compareTo(new BigDecimal("2.5")) >= 0 ? "REFER" : "FAIL";
            s.add("rental_application", "username", who[i], "created_at", s.minutesAgo(60 * 24 * (i + 1)), "status", st[i], "property_id", rent.get(i).get("id"),
                    "move_in", s.day(21 + i * 7), "term_months", 12, "occupants", i + 1, "monthly_income", s.money(income[i]), "employer", "Northfield Logistics", "has_pets", "No",
                    "message", "Looking for a long let.", "rent", r, "affordability", ratio, "credit_score", 640 + i * 40, "screening", scr,
                    "decision_note", "PASS".equals(scr) ? "Income and credit meet the guidelines." : "REFER".equals(scr) ? "Borderline: agent to review references." : "Income is too low for this rent.");
        }
        // mei.lin is already a tenant: lease signed 45 days ago, one month paid, one late, one due soon
        Map<String, Object> p = rent.get(3);
        BigDecimal r = HookUtil.bd(p.get("price"));
        long lease = s.add("lease", "username", "mei.lin", "created_at", s.minutesAgo(60 * 24 * 46), "status", "ACTIVE", "property_id", p.get("id"), "lease_no", s.code("LS-", 6),
                "start_date", s.day(-45), "term_months", 12, "monthly_rent", r, "deposit", HookUtil.round(r.multiply(new BigDecimal("60")).divide(new BigDecimal("52"), 2, java.math.RoundingMode.HALF_UP)), "signed_on", s.day(-46));
        s.add("rent_payment", "username", "mei.lin", "created_at", s.minutesAgo(60 * 24 * 45), "status", "PAID", "lease_id", lease, "due_on", s.day(-45), "amount", r, "paid_on", s.day(-45));
        s.add("rent_payment", "username", "mei.lin", "created_at", s.minutesAgo(60 * 24 * 15), "status", "LATE", "lease_id", lease, "due_on", s.day(-15), "amount", s.money(r.multiply(new BigDecimal("1.05"))));
        s.add("rent_payment", "username", "mei.lin", "created_at", s.minutesAgo(60 * 24 * 15), "status", "DUE", "lease_id", lease, "due_on", s.day(15), "amount", r);
        s.store.jdbc().update("UPDATE re_property SET listing_status = 'LET' WHERE id = ?", p.get("id"));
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
        ensureRentals(s);
        seedRenter(s, u);
        List<Map<String, Object>> props = s.store.jdbc().queryForList("SELECT id, price FROM re_property WHERE listing_status = 'AVAILABLE' ORDER BY id");
        if (props.size() < 6) return;
        s.add("viewing", "username", u, "created_at", s.minutesAgo(60 * 24 * 3), "status", "CONFIRMED", "property_id", props.get(0).get("id"), "viewing_time", s.at(3, 11, 30), "notes", "Interested in the garden.");
        s.add("viewing", "username", u, "created_at", s.minutesAgo(60 * 24), "status", "REQUESTED", "property_id", props.get(3).get("id"), "viewing_time", s.at(5, 15, 0), "notes", "");
        s.add("viewing", "username", u, "created_at", s.minutesAgo(60 * 24 * 12), "status", "COMPLETED", "property_id", props.get(4).get("id"), "viewing_time", s.at(-9, 10, 0), "notes", "Lovely light.");
        s.add("offer", "username", u, "created_at", s.minutesAgo(60 * 24 * 2), "status", "SUBMITTED", "property_id", props.get(4).get("id"),
                "amount", s.money(HookUtil.bd(props.get(4).get("price")).multiply(new BigDecimal("0.97"))), "message", "We loved the flat and can move quickly.");
    }

    /** A renter's own sample data: one application under review, an approved one with a lease waiting to be signed, and a live tenancy with rent due. */
    private void seedRenter(Seeder s, String u) {
        List<Map<String, Object>> rent = s.store.jdbc().queryForList("SELECT id, price FROM re_property WHERE listing_type = 'Rent' ORDER BY id");
        if (rent.size() < 5) return;
        BigDecimal r1 = HookUtil.bd(rent.get(1).get("price")), r2 = HookUtil.bd(rent.get(2).get("price")), r4 = HookUtil.bd(rent.get(4).get("price"));
        s.add("rental_application", "username", u, "created_at", s.minutesAgo(60 * 24), "status", "REFERENCING", "property_id", rent.get(1).get("id"), "move_in", s.day(30), "term_months", 12,
                "occupants", 2, "monthly_income", s.money(r1.doubleValue() * 3.2), "employer", "Brightside Retail", "has_pets", "No", "message", "Two adults, no pets.",
                "rent", r1, "affordability", new BigDecimal("3.20"), "credit_score", 712, "screening", "PASS", "decision_note", "Income and credit meet the guidelines.");
        long app2 = s.add("rental_application", "username", u, "created_at", s.minutesAgo(60 * 24 * 4), "status", "APPROVED", "property_id", rent.get(2).get("id"), "move_in", s.day(14), "term_months", 12,
                "occupants", 1, "monthly_income", s.money(r2.doubleValue() * 3.5), "employer", "Brightside Retail", "has_pets", "Yes", "message", "One small dog.",
                "rent", r2, "affordability", new BigDecimal("3.50"), "credit_score", 745, "screening", "PASS", "decision_note", "Approved by the agent.");
        s.add("lease", "username", u, "created_at", s.minutesAgo(60 * 24 * 3), "status", "PENDING_SIGNATURE", "property_id", rent.get(2).get("id"), "lease_no", s.code("LS-", 6), "application_id", app2,
                "start_date", s.day(14), "term_months", 12, "monthly_rent", r2, "deposit", HookUtil.round(r2.multiply(new BigDecimal("60")).divide(new BigDecimal("52"), 2, java.math.RoundingMode.HALF_UP)));
        long lease = s.add("lease", "username", u, "created_at", s.minutesAgo(60 * 24 * 70), "status", "ACTIVE", "property_id", rent.get(4).get("id"), "lease_no", s.code("LS-", 6),
                "start_date", s.day(-65), "term_months", 12, "monthly_rent", r4, "deposit", HookUtil.round(r4.multiply(new BigDecimal("60")).divide(new BigDecimal("52"), 2, java.math.RoundingMode.HALF_UP)), "signed_on", s.day(-70));
        s.add("rent_payment", "username", u, "created_at", s.minutesAgo(60 * 24 * 65), "status", "PAID", "lease_id", lease, "due_on", s.day(-65), "amount", r4, "paid_on", s.day(-65));
        s.add("rent_payment", "username", u, "created_at", s.minutesAgo(60 * 24 * 35), "status", "PAID", "lease_id", lease, "due_on", s.day(-35), "amount", r4, "paid_on", s.day(-34));
        s.add("rent_payment", "username", u, "created_at", s.minutesAgo(60 * 24 * 5), "status", "DUE", "lease_id", lease, "due_on", s.day(-5), "amount", r4);
        s.add("rent_payment", "username", u, "created_at", s.minutesAgo(60 * 24 * 5), "status", "DUE", "lease_id", lease, "due_on", s.day(25), "amount", r4);
    }
}
