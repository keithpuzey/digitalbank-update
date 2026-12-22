package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiCover: product range, risk-rated quotes, accepting a quote issues a policy, claims with an adjuster workflow. */
@Component
public class InsuranceVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("insurance", "DigiCover", "Insurance", "fa-shield", "#5e35b1", "#341a7a")
                .look("side", "cover", "dashboard")
                .tagline("Quote, buy a policy, make a claim")
                .intro("Get a risk-rated quote, accept it to issue a policy, then claim against it and follow the adjuster's decision through to payout.")
                .highlight("Instant risk-based quotes", "Quote to policy conversion", "Claims workflow with adjuster", "Payout tracking");

        v.entity(EntityDef.catalog("product", "ins_product", "Insurance product", "Products", "fa-umbrella")
                .text("code", "Code").req().len(20)
                .text("name", "Name").req().len(120)
                .select("product_line", "Line", "AUTO", "HOME", "LIFE", "TRAVEL", "PET", "HEALTH").req()
                .money("base_premium", "Base annual premium").req()
                .money("max_cover", "Maximum cover").req()
                .area("description", "Description").len(600).hide()
                .flag("active", "On sale").def("1")
                .grid().title("name").subtitle("code").badge("product_line").price("base_premium")
                .search("name", "code", "description").facets("product_line")
                .list("code", "name", "product_line", "base_premium", "max_cover")
                .cta("Get a quote", "fa-calculator", "quote", "product_id").order("product_line, name"));

        v.entity(EntityDef.record("quote", "ins_quote", "Quote", "Quotes", "fa-calculator").view("cards")
                .statuses("QUOTED", "ACCEPTED", "DECLINED", "EXPIRED")
                .ref("product_id", "Product", "product", "name").req().where("active = 1")
                .money("cover_amount", "Cover amount").req()
                .intf("applicant_age", "Your age").req().range(18, 99).def("35")
                .select("risk_level", "Risk profile", "LOW", "MEDIUM", "HIGH").req().def("MEDIUM")
                .intf("claim_free_years", "Claim-free years").range(0, 40).def("0")
                .money("premium", "Annual premium").sys()
                .date("valid_until", "Valid until").sys()
                .list("id", "product_id", "cover_amount", "premium", "valid_until", "status")
                .revenue("premium").createLabel("Get a quote")
                .action("accept", "Accept & buy policy", "fa-check", "success", "ACCEPTED", "QUOTED")
                .action("decline", "Decline", "fa-times", "secondary", "DECLINED", "QUOTED"));

        EntityDef policy = EntityDef.record("policy", "ins_policy", "Policy", "Policies", "fa-file-text-o").view("cards")
                .statuses("ACTIVE", "CANCELLED", "LAPSED")
                .text("policy_no", "Policy number").sys()
                .ref("product_id", "Product", "product", "name").sys()
                .money("cover_amount", "Cover").sys()
                .money("premium", "Annual premium").sys()
                .date("start_on", "Starts").sys()
                .date("end_on", "Ends").sys()
                .title("policy_no").list("policy_no", "product_id", "cover_amount", "premium", "end_on", "status").systemOnly()
                .action("cancel", "Cancel policy", "fa-ban", "danger", "CANCELLED", "ACTIVE");
        policy.lastAction().confirm("Cancel this policy?");
        policy.adminAction("lapse", "Mark lapsed", "fa-exclamation-triangle", "warning", "LAPSED", "ACTIVE")
                .child("claim", "policy_id", "Claims on this policy");
        v.entity(policy);

        v.entity(EntityDef.record("claim", "ins_claim", "Claim", "Claims", "fa-medkit").view("board")
                .statuses("SUBMITTED", "UNDER_REVIEW", "APPROVED", "REJECTED", "PAID")
                .text("claim_no", "Claim number").sys()
                .ref("policy_id", "Policy", "policy", "policy_no").req().where("status = 'ACTIVE'")
                .date("incident_on", "Incident date").req()
                .money("claim_amount", "Amount claimed").req()
                .money("payout", "Payout").sys()
                .area("description", "What happened?").req().len(800)
                .area("decision_note", "Adjuster note").sys().len(300)
                .title("claim_no").list("claim_no", "policy_id", "claim_amount", "payout", "status", "created_at")
                .createLabel("Make a claim")
                .action("withdraw", "Withdraw claim", "fa-undo", "secondary", "REJECTED", "SUBMITTED")
                .adminAction("review", "Start review", "fa-search", "info", "UNDER_REVIEW", "SUBMITTED")
                .adminAction("approve", "Approve", "fa-check", "success", "APPROVED", "UNDER_REVIEW")
                .adminAction("reject", "Reject", "fa-times", "danger", "REJECTED", "UNDER_REVIEW")
                .adminAction("pay", "Pay out", "fa-money", "primary", "PAID", "APPROVED"));

        v.lookup("claim", "claim_no", "Find a claim by number");

        v.kpi("Products on sale", "fa-umbrella", "SELECT COUNT(*) FROM ins_product WHERE active = 1")
         .kpi("Active policies", "fa-file-text-o", "SELECT COUNT(*) FROM ins_policy WHERE status = 'ACTIVE'")
         .kpiMoney("Annual premium book", "fa-money", "SELECT COALESCE(SUM(premium),0) FROM ins_policy WHERE status = 'ACTIVE'")
         .kpi("Open claims", "fa-medkit", "SELECT COUNT(*) FROM ins_claim WHERE status IN ('SUBMITTED','UNDER_REVIEW','APPROVED')")
         .myKpi("My policies", "fa-shield", "SELECT COUNT(*) FROM ins_policy WHERE username = ? AND status = 'ACTIVE'");
        return v;
    }

    /** premium = base x cover factor x age factor x risk factor x no-claims discount. */
    static BigDecimal premium(BigDecimal base, BigDecimal cover, BigDecimal max, int age, String risk, int claimFree) {
        double coverFactor = 0.6 + 0.9 * Math.min(1.0, cover.doubleValue() / Math.max(1.0, max.doubleValue()));
        double ageFactor = age < 25 ? 1.45 : age < 40 ? 1.0 : age < 60 ? 1.15 : 1.5;
        double riskFactor = "LOW".equals(risk) ? 0.85 : "HIGH".equals(risk) ? 1.6 : 1.0;
        double discount = 1.0 - Math.min(0.35, claimFree * 0.05);
        return HookUtil.round(base.multiply(BigDecimal.valueOf(coverFactor * ageFactor * riskFactor * discount)));
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if ("quote".equals(e.key)) {
            Map<String, Object> p = HookUtil.row(c, "product", HookUtil.l(v.get("product_id")));
            BigDecimal cover = HookUtil.bd(v.get("cover_amount")), max = HookUtil.bd(p.get("max_cover"));
            if (cover.signum() <= 0 || cover.compareTo(max) > 0)
                throw new PlatformException("Cover must be between $1 and $" + max.toPlainString() + " for this product.");
            v.put("premium", premium(HookUtil.bd(p.get("base_premium")), cover, max, HookUtil.i(v.get("applicant_age")),
                    String.valueOf(v.get("risk_level")), HookUtil.i(v.get("claim_free_years"))));
            v.put("valid_until", java.sql.Date.valueOf(LocalDate.now().plusDays(30)));
        } else if ("claim".equals(e.key)) {
            Map<String, Object> pol = HookUtil.row(c, "policy", HookUtil.l(v.get("policy_id")));
            if (HookUtil.bd(v.get("claim_amount")).compareTo(HookUtil.bd(pol.get("cover_amount"))) > 0)
                throw new PlatformException("The claim cannot exceed the policy cover of $" + pol.get("cover_amount") + ".");
            if (v.get("incident_on") instanceof java.sql.Date d && d.toLocalDate().isAfter(LocalDate.now()))
                throw new PlatformException("The incident date cannot be in the future.");
            v.put("claim_no", HookUtil.ref("CL-", 7));
        }
    }

    @Override
    public void beforeAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a, Map<String, Object> sets) {
        if ("quote".equals(e.key) && "accept".equals(a.key)) {
            if (rec.get("valid_until") instanceof java.sql.Date d && d.toLocalDate().isBefore(LocalDate.now()))
                throw new PlatformException("This quote has expired. Please request a new one.");
        } else if ("claim".equals(e.key)) {
            if ("approve".equals(a.key)) { sets.put("payout", rec.get("claim_amount")); sets.put("decision_note", "Approved after review."); }
            if ("reject".equals(a.key)) sets.put("decision_note", "Not covered under the policy terms.");
        }
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("quote".equals(e.key) && "accept".equals(a.key)) {
            c.store.insert(c.vertical.entity("policy"), policyValues(rec));
        }
    }

    private static Map<String, Object> policyValues(Map<String, Object> quote) {
        Map<String, Object> p = new java.util.LinkedHashMap<>();
        p.put("username", quote.get("username"));
        p.put("status", "ACTIVE");
        p.put("policy_no", HookUtil.ref("POL-", 7));
        p.put("product_id", quote.get("product_id"));
        p.put("cover_amount", quote.get("cover_amount"));
        p.put("premium", quote.get("premium"));
        p.put("start_on", java.sql.Date.valueOf(LocalDate.now()));
        p.put("end_on", java.sql.Date.valueOf(LocalDate.now().plusYears(1)));
        return p;
    }

    @Override
    public void seed(Seeder s) {
        Object[][] p = {
            { "AUTO-STD", "Standard Car Insurance", "AUTO", 540.0, 50000.0, "Third party, fire and theft plus accidental damage." },
            { "AUTO-PRM", "Premium Car Insurance", "AUTO", 780.0, 90000.0, "Comprehensive cover with courtesy car and breakdown assistance." },
            { "HOME-BLD", "Buildings Insurance", "HOME", 320.0, 500000.0, "Structure of your home against fire, flood and storm." },
            { "HOME-CNT", "Contents Insurance", "HOME", 180.0, 60000.0, "Your belongings at home, with optional accidental damage." },
            { "LIFE-TRM", "Term Life Insurance", "LIFE", 260.0, 750000.0, "Fixed-term cover paying out a lump sum." },
            { "TRVL-SGL", "Single Trip Travel", "TRAVEL", 45.0, 2000000.0, "Medical, cancellation and baggage cover for one trip." },
            { "TRVL-ANN", "Annual Multi-Trip Travel", "TRAVEL", 120.0, 5000000.0, "Unlimited trips of up to 31 days each, all year." },
            { "PET-STD", "Pet Insurance", "PET", 210.0, 8000.0, "Vet fees for accidents and illness." },
            { "HLTH-PRV", "Private Health Cover", "HEALTH", 960.0, 1000000.0, "Fast access to specialists and private treatment." },
        };
        for (Object[] r : p)
            s.add("product", "code", r[0], "name", r[1], "product_line", r[2], "base_premium", s.money((Double) r[3]), "max_cover", s.money((Double) r[4]),
                    "description", r[5], "active", 1);
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> products = s.store.jdbc().queryForList("SELECT id, base_premium, max_cover FROM ins_product WHERE active = 1");
        if (products.isEmpty()) return;
        long firstPolicy = 0;
        for (int i = 0; i < 2; i++) {
            Map<String, Object> p = products.get(i % products.size());
            BigDecimal max = HookUtil.bd(p.get("max_cover")), cover = HookUtil.round(max.multiply(new BigDecimal("0.4")));
            BigDecimal prem = premium(HookUtil.bd(p.get("base_premium")), cover, max, 38, "MEDIUM", 2);
            long id = s.add("policy", "username", u, "created_at", s.minutesAgo(60 * 24 * (40 + i * 30)), "status", "ACTIVE", "policy_no", s.code("POL-", 7),
                    "product_id", p.get("id"), "cover_amount", cover, "premium", prem, "start_on", s.day(-40 - i * 30), "end_on", s.day(325 - i * 30));
            if (i == 0) firstPolicy = id;
        }
        s.add("quote", "username", u, "created_at", s.minutesAgo(60 * 5), "status", "QUOTED", "product_id", products.get(2 % products.size()).get("id"),
                "cover_amount", new BigDecimal("250000.00"), "applicant_age", 38, "risk_level", "LOW", "claim_free_years", 4,
                "premium", new BigDecimal("298.40"), "valid_until", s.day(25));
        String[][] claims = { { "SUBMITTED", "Water damage after a burst pipe in the kitchen.", "1850.00" },
                { "UNDER_REVIEW", "Rear bumper damaged in a car park.", "620.00" }, { "PAID", "Stolen bicycle from the garage.", "900.00" } };
        for (String[] c : claims) {
            BigDecimal amt = new BigDecimal(c[2]);
            s.add("claim", "username", u, "created_at", s.minutesAgo(60 * 24 * s.between(3, 20)), "status", c[0], "claim_no", s.code("CL-", 7),
                    "policy_id", firstPolicy, "incident_on", s.day(-s.between(10, 30)), "claim_amount", amt, "payout", "PAID".equals(c[0]) ? amt : null,
                    "description", c[1], "decision_note", "PAID".equals(c[0]) ? "Approved after review." : null);
        }
    }
}
