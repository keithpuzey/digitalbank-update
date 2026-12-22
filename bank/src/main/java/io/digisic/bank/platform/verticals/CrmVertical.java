package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiCRM: leads, accounts, contacts, a sales pipeline, activities and support cases, with Sales rep and Sales manager scenarios. All companies and people are fictional. */
@Component
public class CrmVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("crm", "DigiCRM", "Customer relationship management", "fa-users", "#534AB7", "#26215C")
                .tagline("Leads, accounts, deals and customer cases in one place")
                .intro("A customer relationship management demo with two scenarios: a sales rep works leads, accounts, contacts, the pipeline, activities and cases, while a sales manager sees everyone's deals and cases. All companies and people are fictional.")
                .highlight("Sales rep and Sales manager scenarios", "Pipeline board with deal stages", "Lead conversion to account, contact and deal", "Activities and support cases")
                .look("side", "crm", "crm");

        v.role(new VerticalDef.Role("rep", "Sales rep", "fa-user", "Work your leads, deals and cases")
                .intro("Qualify leads, convert them, move deals along the pipeline, log calls and meetings, and keep customer cases moving.")
                .highlight("Lead conversion", "Pipeline board", "Activities", "Cases"));
        v.role(new VerticalDef.Role("manager", "Sales manager", "fa-line-chart", "See the whole team's pipeline")
                .intro("See every rep's deals, leads, activities and cases, and step in on any of them.")
                .highlight("Team pipeline", "All reps' leads and cases", "Forecast figures"));

        v.entity(EntityDef.record("opportunity", "crm_opportunity", "Deal", "Pipeline", "fa-bar-chart")
                .statuses("QUALIFIED", "PROPOSAL", "NEGOTIATION", "WON", "LOST")
                .text("name", "Deal name").req().len(120)
                .ref("account_id", "Account", "account", "name").req()
                .money("amount", "Amount").req()
                .date("close_date", "Expected close")
                .text("next_step", "Next step").len(200)
                .title("name").subtitle("account_id").price("amount")
                .list("name", "account_id", "amount", "close_date", "status", "username").userLabel("Owner").viewAll("manager")
                .view("board").revenue("amount").createLabel("New deal").order("close_date")
                .action("proposal", "Send proposal", "fa-file-text-o", "primary", "PROPOSAL", "QUALIFIED")
                .action("negotiate", "Start negotiation", "fa-handshake-o", "primary", "NEGOTIATION", "PROPOSAL")
                .action("won", "Mark as won", "fa-trophy", "success", "WON", "PROPOSAL", "NEGOTIATION")
                .action("lost", "Mark as lost", "fa-times", "danger", "LOST", "QUALIFIED", "PROPOSAL", "NEGOTIATION")
                .action("reopen", "Reopen", "fa-undo", "warning", "QUALIFIED", "LOST"));

        v.entity(EntityDef.record("lead", "crm_lead", "Lead", "Leads", "fa-user-plus")
                .statuses("NEW", "CONTACTED", "QUALIFIED", "CONVERTED", "DISQUALIFIED")
                .text("name", "Contact name").req().len(120)
                .text("company", "Company").req().len(120)
                .text("email", "Email").len(120)
                .select("source", "Source", "Web", "Referral", "Event", "Partner", "Cold call").def("Web")
                .select("rating", "Rating", "Hot", "Warm", "Cold").def("Warm")
                .area("notes", "Notes").len(300)
                .title("name").subtitle("company").badge("rating")
                .list("name", "company", "source", "rating", "status", "username").userLabel("Owner").viewAll("manager")
                .search("name", "company", "email").facets("source", "rating").view("cards").createLabel("Add lead").order("created_at DESC")
                .action("contact", "Mark contacted", "fa-phone", "primary", "CONTACTED", "NEW")
                .action("qualify", "Qualify", "fa-check", "primary", "QUALIFIED", "NEW", "CONTACTED")
                .action("convert", "Convert to account and deal", "fa-exchange", "success", "CONVERTED", "QUALIFIED")
                .action("disqualify", "Disqualify", "fa-ban", "danger", "DISQUALIFIED", "NEW", "CONTACTED", "QUALIFIED"));

        v.entity(EntityDef.record("account", "crm_account", "Account", "Accounts", "fa-building")
                .statuses("PROSPECT", "CUSTOMER", "INACTIVE")
                .text("name", "Company").req().len(120)
                .select("industry", "Industry", "Software", "Retail", "Energy", "Healthcare", "Logistics", "Finance", "Manufacturing").def("Software")
                .select("size_band", "Size", "1-50", "51-250", "251-1000", "1000+").def("51-250")
                .text("city", "City").len(60)
                .text("website", "Website").len(120)
                .money("annual_revenue", "Annual revenue")
                .title("name").subtitle("industry").badge("size_band")
                .list("name", "industry", "size_band", "city", "status", "username").userLabel("Owner").viewAll("manager")
                .search("name", "city").facets("industry", "size_band").view("cards").createLabel("Add account").order("name")
                .action("customer", "Make customer", "fa-check", "success", "CUSTOMER", "PROSPECT")
                .action("deactivate", "Mark inactive", "fa-ban", "warning", "INACTIVE", "PROSPECT", "CUSTOMER")
                .action("reactivate", "Reactivate", "fa-undo", "primary", "PROSPECT", "INACTIVE"));

        v.entity(EntityDef.record("contact", "crm_contact", "Contact", "Contacts", "fa-address-book")
                .statuses("ACTIVE", "INACTIVE")
                .text("name", "Name").req().len(120)
                .text("job_title", "Job title").len(80)
                .ref("account_id", "Account", "account", "name").req()
                .text("email", "Email").len(120)
                .text("phone", "Phone").len(40)
                .title("name").subtitle("job_title")
                .list("name", "job_title", "account_id", "email", "phone", "username").userLabel("Owner").viewAll("manager")
                .search("name", "email", "job_title").view("cards").createLabel("Add contact").order("name")
                .action("deactivate", "Mark inactive", "fa-ban", "warning", "INACTIVE", "ACTIVE")
                .action("reactivate", "Reactivate", "fa-undo", "primary", "ACTIVE", "INACTIVE"));

        v.entity(EntityDef.record("activity", "crm_activity", "Activity", "Activities", "fa-check-square-o")
                .statuses("OPEN", "DONE", "CANCELLED")
                .text("subject", "Subject").req().len(160)
                .select("activity_type", "Type", "Call", "Email", "Meeting", "Task").req().def("Call")
                .datetime("due_at", "Due").req()
                .ref("account_id", "Account", "account", "name").req()
                .area("notes", "Notes").len(300)
                .title("subject").subtitle("account_id").badge("activity_type")
                .list("subject", "activity_type", "account_id", "due_at", "status", "username").userLabel("Owner").viewAll("manager")
                .view("agenda").createLabel("Log an activity").order("due_at")
                .action("done", "Mark done", "fa-check", "success", "DONE", "OPEN")
                .action("cancel", "Cancel", "fa-ban", "danger", "CANCELLED", "OPEN")
                .action("reopen", "Reopen", "fa-undo", "warning", "OPEN", "DONE", "CANCELLED"));

        v.entity(EntityDef.record("case", "crm_case", "Case", "Cases", "fa-life-ring")
                .statuses("NEW", "IN_PROGRESS", "RESOLVED", "CLOSED")
                .text("subject", "Subject").req().len(160)
                .ref("account_id", "Account", "account", "name").req()
                .select("priority", "Priority", "Low", "Medium", "High", "Urgent").req().def("Medium")
                .area("description", "What happened").len(400)
                .title("subject").subtitle("account_id").badge("priority")
                .list("subject", "account_id", "priority", "status", "created_at", "username").userLabel("Owner").viewAll("manager")
                .view("board").createLabel("Open a case").order("created_at DESC")
                .action("start", "Start work", "fa-play", "primary", "IN_PROGRESS", "NEW")
                .action("resolve", "Resolve", "fa-check", "success", "RESOLVED", "NEW", "IN_PROGRESS")
                .action("close", "Close", "fa-lock", "primary", "CLOSED", "RESOLVED")
                .action("reopen", "Reopen", "fa-undo", "warning", "IN_PROGRESS", "RESOLVED", "CLOSED"));

        v.myKpiMoney("Open pipeline", "fa-bar-chart", "SELECT COALESCE(SUM(amount), 0) FROM crm_opportunity WHERE username = ? AND status IN ('QUALIFIED','PROPOSAL','NEGOTIATION')").forRole("rep");
        v.myKpiMoney("Won this quarter", "fa-trophy", "SELECT COALESCE(SUM(amount), 0) FROM crm_opportunity WHERE username = ? AND status = 'WON'").forRole("rep");
        v.myKpi("Leads to work", "fa-user-plus", "SELECT COUNT(*) FROM crm_lead WHERE username = ? AND status IN ('NEW','CONTACTED','QUALIFIED')").forRole("rep");
        v.myKpi("Open cases", "fa-life-ring", "SELECT COUNT(*) FROM crm_case WHERE username = ? AND status IN ('NEW','IN_PROGRESS')").forRole("rep");
        v.kpiMoney("Team pipeline", "fa-bar-chart", "SELECT COALESCE(SUM(amount), 0) FROM crm_opportunity WHERE status IN ('QUALIFIED','PROPOSAL','NEGOTIATION')").forRole("manager");
        v.kpiMoney("Team won", "fa-trophy", "SELECT COALESCE(SUM(amount), 0) FROM crm_opportunity WHERE status = 'WON'").forRole("manager");
        v.kpi("Leads across the team", "fa-user-plus", "SELECT COUNT(*) FROM crm_lead WHERE status IN ('NEW','CONTACTED','QUALIFIED')").forRole("manager");
        v.kpi("Open cases", "fa-life-ring", "SELECT COUNT(*) FROM crm_case WHERE status IN ('NEW','IN_PROGRESS')").forRole("manager");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if ("opportunity".equals(e.key) && HookUtil.bd(v.get("amount")).signum() <= 0) throw new PlatformException("The deal amount must be more than zero.");
    }

    /** Converting a lead creates the account, the contact and a first deal for the same owner. */
    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("opportunity".equals(e.key) && ("won".equals(a.key))) {
            c.jdbc.update("UPDATE crm_account SET status = 'CUSTOMER' WHERE id = ? AND status = 'PROSPECT'", rec.get("account_id"));
            return;
        }
        if (!"lead".equals(e.key) || !"convert".equals(a.key)) return;
        Object owner = rec.get("username");
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        Map<String, Object> acct = new LinkedHashMap<>();
        acct.put("username", owner); acct.put("created_at", now); acct.put("status", "PROSPECT");
        acct.put("name", rec.get("company")); acct.put("industry", "Software"); acct.put("size_band", "51-250");
        long accountId = c.store.insert(c.vertical.entity("account"), acct);
        Map<String, Object> ct = new LinkedHashMap<>();
        ct.put("username", owner); ct.put("created_at", now); ct.put("status", "ACTIVE");
        ct.put("name", rec.get("name")); ct.put("email", rec.get("email")); ct.put("account_id", accountId);
        c.store.insert(c.vertical.entity("contact"), ct);
        Map<String, Object> op = new LinkedHashMap<>();
        op.put("username", owner); op.put("created_at", now); op.put("status", "QUALIFIED");
        op.put("name", rec.get("company") + " - new business"); op.put("account_id", accountId);
        op.put("amount", new BigDecimal("15000.00")); op.put("close_date", java.sql.Date.valueOf(java.time.LocalDate.now().plusDays(45)));
        op.put("next_step", "Discovery call");
        c.store.insert(c.vertical.entity("opportunity"), op);
    }

    // ---------------------------------------------------------------- demo data

    @Override
    public void seed(Seeder s) { ensureTeam(s); }

    /** Two synthetic reps so the manager always has a team to look at. Safe to call repeatedly. */
    private void ensureTeam(Seeder s) {
        Integer have = s.store.jdbc().queryForObject("SELECT COUNT(*) FROM crm_account WHERE username = 'alex.morgan'", Integer.class);
        if (have != null && have > 0) return;
        populate(s, "alex.morgan", 0);
        populate(s, "priya.shah", 1);
    }

    @Override
    public void seedUser(Seeder s, String u) {
        ensureTeam(s);
        populate(s, u, 2);
    }

    private void populate(Seeder s, String u, int k) {
        String[][] accts = {
            { "Harbour Logistics", "Logistics", "251-1000", "Rotterdam" }, { "Brightside Foods", "Retail", "51-250", "Leeds" },
            { "Kestrel Energy", "Energy", "1000+", "Aberdeen" }, { "Lumen Health", "Healthcare", "251-1000", "Dublin" },
            { "Orchard Retail", "Retail", "51-250", "Bristol" }, { "Summit Software", "Software", "1-50", "Austin" },
            { "Meridian Finance", "Finance", "1000+", "Zurich" }, { "Foundry Works", "Manufacturing", "251-1000", "Stuttgart" },
        };
        String[][] people = {
            { "Amira Khan", "Head of Operations" }, { "Luca Bianchi", "IT Director" }, { "Sara Okoye", "Finance Manager" }, { "Tom Reilly", "CEO" },
            { "Mei Lin", "Procurement Lead" }, { "Jonas Weber", "VP Engineering" }, { "Ines Duarte", "Customer Success Lead" }, { "Noah Fischer", "COO" },
        };
        long[] ids = new long[4];
        for (int i = 0; i < 4; i++) {
            String[] a = accts[(i + k * 2) % accts.length];
            String[] p = people[(i + k * 3) % people.length];
            ids[i] = s.add("account", "username", u, "created_at", s.minutesAgo(60 * 24 * (40 - i * 7)), "status", i < 2 ? "CUSTOMER" : "PROSPECT",
                    "name", a[0], "industry", a[1], "size_band", a[2], "city", a[3], "website", "www." + a[0].toLowerCase().replace(' ', '-') + ".example",
                    "annual_revenue", s.money(2_000_000 * (i + 2)));
            s.add("contact", "username", u, "created_at", s.minutesAgo(60 * 24 * (38 - i * 7)), "status", "ACTIVE", "name", p[0], "job_title", p[1],
                    "email", p[0].toLowerCase().replace(' ', '.') + "@" + a[0].toLowerCase().replace(' ', '-') + ".example", "phone", "+44 20 7946 0" + (100 + i * 13 + k),
                    "account_id", ids[i]);
        }
        String[] stages = { "QUALIFIED", "PROPOSAL", "NEGOTIATION", "WON", "QUALIFIED", "LOST" };
        double[] amounts = { 18000, 42000, 64000, 31000, 9500, 27000 };
        String[] names = { "Platform renewal", "Analytics rollout", "Expansion to new sites", "Licences", "Pilot project", "Managed service" };
        for (int i = 0; i < stages.length; i++)
            s.add("opportunity", "username", u, "created_at", s.minutesAgo(60 * 24 * (30 - i * 4)), "status", stages[i], "name", names[i],
                    "account_id", ids[i % 4], "amount", s.money(amounts[i] + k * 3000), "close_date", s.day(10 + i * 9 - (stages[i].equals("WON") ? 30 : 0)),
                    "next_step", i == 2 ? "Agree final terms" : "Follow up this week");
        String[][] leads = { { "Wei Zhang", "Wingtip Toys", "Hot", "Web" }, { "Hannah Cole", "Litware", "Warm", "Referral" }, { "Omar Haddad", "Proseware", "Cold", "Event" }, { "Elena Petrova", "Tailspin", "Hot", "Partner" } };
        String[] ls = { "NEW", "CONTACTED", "QUALIFIED", "NEW" };
        for (int i = 0; i < leads.length; i++)
            s.add("lead", "username", u, "created_at", s.minutesAgo(60 * 24 * (6 - i)), "status", ls[i], "name", leads[i][0], "company", leads[i][1],
                    "email", leads[i][0].toLowerCase().replace(' ', '.') + "@" + leads[i][1].toLowerCase() + ".example", "source", leads[i][3], "rating", leads[i][2], "notes", "Asked for a demo.");
        String[][] acts = { { "Call to agree next steps", "Call" }, { "Send revised quote", "Email" }, { "Product demo", "Meeting" }, { "Prepare renewal paperwork", "Task" } };
        for (int i = 0; i < acts.length; i++)
            s.add("activity", "username", u, "created_at", s.minutesAgo(60 * 24 * 2), "status", i == 3 ? "DONE" : "OPEN", "subject", acts[i][0], "activity_type", acts[i][1],
                    "due_at", s.at(i == 3 ? -1 : i, 10 + i, i % 2 == 0 ? 0 : 30), "account_id", ids[i % 4], "notes", "");
        String[][] cases = { { "Cannot export monthly report", "High" }, { "Invoice shows wrong VAT", "Medium" }, { "Request for extra user seats", "Low" } };
        String[] cs = { "NEW", "IN_PROGRESS", "RESOLVED" };
        for (int i = 0; i < cases.length; i++)
            s.add("case", "username", u, "created_at", s.minutesAgo(60 * 24 * (4 - i)), "status", cs[i], "subject", cases[i][0], "account_id", ids[i % 2], "priority", cases[i][1],
                    "description", "Reported by the customer by email.");
    }
}
