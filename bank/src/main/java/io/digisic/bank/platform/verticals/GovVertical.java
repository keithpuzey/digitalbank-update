package io.digisic.bank.platform.verticals;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiGov: citizen services with fees and service levels, applications reviewed by caseworkers, and office appointments. */
@Component
public class GovVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("gov", "DigiGov", "Public Sector", "fa-institution", "#37474f", "#12202a")
                .look("top", "gov", "dashboard")
                .tagline("Apply for permits, licences and benefits")
                .intro("Citizen self-service: choose a service, apply, pay the fee, respond to information requests and book an office appointment.")
                .highlight("Service catalogue with SLAs", "Application case tracking", "Information requests", "Office appointments");

        v.entity(EntityDef.catalog("service", "gov_service", "Service", "Services", "fa-file-text")
                .text("code", "Code").req().len(20)
                .text("name", "Name").req().len(120)
                .select("department", "Department", "Housing", "Transport", "Environment", "Social Care", "Licensing", "Civil Registration").req()
                .money("fee", "Fee").req()
                .intf("sla_days", "Decision target (days)").req().range(1, 365)
                .area("description", "Description").len(600).hide()
                .flag("active", "Open for applications").def("1")
                .grid().title("name").subtitle("code").badge("department").price("fee")
                .search("name", "code", "description").facets("department")
                .list("code", "name", "department", "fee", "sla_days")
                .cta("Apply now", "fa-pencil", "application", "service_id").order("department, name"));

        v.entity(EntityDef.catalog("office", "gov_office", "Office", "Offices", "fa-building-o")
                .text("name", "Name").req().len(100).text("city", "City").len(60).text("address", "Address").len(200)
                .text("office_label", "Label").req().len(120)
                .title("office_label").list("name", "city", "address").adminOnlyCreate().order("city"));

        EntityDef application = EntityDef.record("application", "gov_application", "Application", "Applications", "fa-folder-open-o").view("board")
                .statuses("SUBMITTED", "IN_REVIEW", "INFO_REQUESTED", "APPROVED", "REJECTED", "ISSUED")
                .text("ref_no", "Reference").sys()
                .ref("service_id", "Service", "service", "name").req().where("active = 1")
                .text("applicant_name", "Applicant name").req().len(120).profile("fullName")
                .area("details", "Application details").req().len(800)
                .money("fee", "Fee").sys()
                .text("fee_paid", "Fee paid").sys()
                .area("decision_note", "Caseworker note").sys().len(300)
                .title("ref_no").list("ref_no", "service_id", "fee", "fee_paid", "status", "created_at")
                .revenue("fee").createLabel("Apply for a service")
                .action("pay", "Pay fee", "fa-credit-card", "primary", null, "SUBMITTED", "IN_REVIEW", "INFO_REQUESTED");
        application.lastAction().set("fee_paid", "YES");
        application
                .action("respond", "Provide requested information", "fa-reply", "info", "IN_REVIEW", "INFO_REQUESTED")
                .action("withdraw", "Withdraw application", "fa-undo", "secondary", "REJECTED", "SUBMITTED", "IN_REVIEW", "INFO_REQUESTED")
                .adminAction("review", "Start review", "fa-search", "info", "IN_REVIEW", "SUBMITTED")
                .adminAction("request_info", "Request information", "fa-question-circle", "warning", "INFO_REQUESTED", "IN_REVIEW")
                .adminAction("approve", "Approve", "fa-check", "success", "APPROVED", "IN_REVIEW")
                .adminAction("reject", "Reject", "fa-times", "danger", "REJECTED", "IN_REVIEW")
                .adminAction("issue", "Issue document", "fa-certificate", "primary", "ISSUED", "APPROVED");
        v.entity(application);

        v.entity(EntityDef.record("appointment", "gov_appointment", "Appointment", "Appointments", "fa-calendar").view("agenda")
                .statuses("BOOKED", "COMPLETED", "CANCELLED")
                .ref("office_id", "Office", "office", "office_label").req()
                .date("appt_on", "Date").req()
                .text("purpose", "Purpose").req().len(200)
                .list("id", "office_id", "appt_on", "purpose", "status").createLabel("Book an appointment")
                .action("cancel", "Cancel", "fa-ban", "danger", "CANCELLED", "BOOKED")
                .adminAction("complete", "Mark attended", "fa-check", "success", "COMPLETED", "BOOKED"));

        v.lookup("application", "ref_no", "Find an application by reference");

        v.kpi("Services", "fa-file-text", "SELECT COUNT(*) FROM gov_service WHERE active = 1")
         .kpi("Applications", "fa-folder-open-o", "SELECT COUNT(*) FROM gov_application")
         .kpi("Awaiting decision", "fa-hourglass-half", "SELECT COUNT(*) FROM gov_application WHERE status IN ('SUBMITTED','IN_REVIEW','INFO_REQUESTED')")
         .kpiMoney("Fees collected", "fa-money", "SELECT COALESCE(SUM(fee),0) FROM gov_application WHERE fee_paid = 'YES'")
         .myKpi("My applications", "fa-folder-open", "SELECT COUNT(*) FROM gov_application WHERE username = ?");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if ("application".equals(e.key)) {
            Map<String, Object> svc = HookUtil.row(c, "service", HookUtil.l(v.get("service_id")));
            v.put("fee", svc.get("fee"));
            v.put("fee_paid", HookUtil.bd(svc.get("fee")).signum() == 0 ? "YES" : "NO");
            v.put("ref_no", "GOV-" + LocalDate.now().getYear() + "-" + HookUtil.ref("", 6));
        } else if ("appointment".equals(e.key)) {
            if (v.get("appt_on") instanceof java.sql.Date d && !d.toLocalDate().isAfter(LocalDate.now()))
                throw new PlatformException("Please choose a date in the future.");
            if (v.get("appt_on") instanceof java.sql.Date d && d.toLocalDate().getDayOfWeek().getValue() >= 6)
                throw new PlatformException("Offices are closed at weekends.");
        }
    }

    @Override
    public void beforeAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a, Map<String, Object> sets) {
        if (!"application".equals(e.key)) return;
        if ("approve".equals(a.key) && !"YES".equals(rec.get("fee_paid"))) throw new PlatformException("The fee has not been paid yet.");
        if ("approve".equals(a.key)) sets.put("decision_note", "Meets the eligibility criteria.");
        if ("reject".equals(a.key)) sets.put("decision_note", "Eligibility criteria not met.");
        if ("request_info".equals(a.key)) sets.put("decision_note", "Please provide supporting evidence.");
    }

    @Override
    public void seed(Seeder s) {
        Object[][] p = {
            { "PRK-001", "Residents' Parking Permit", "Transport", 45.0, 5, "Annual permit for your registered address." },
            { "BLD-010", "Building Works Permit", "Housing", 220.0, 28, "Permission for extensions and structural works." },
            { "BLD-020", "Home Improvement Grant", "Housing", 0.0, 21, "Support for energy efficiency improvements." },
            { "ENV-005", "Waste Collection Bulk Pickup", "Environment", 25.0, 7, "Collection of large household items." },
            { "SOC-100", "Carer's Support Allowance", "Social Care", 0.0, 30, "Financial support for registered carers." },
            { "LIC-050", "Street Trading Licence", "Licensing", 180.0, 14, "Licence to trade from a public pitch." },
            { "LIC-060", "Alcohol Premises Licence", "Licensing", 320.0, 35, "Licence to sell alcohol on or off premises." },
            { "CIV-001", "Birth Certificate Copy", "Civil Registration", 12.5, 3, "Certified copy of a birth record." },
            { "CIV-002", "Marriage Licence", "Civil Registration", 95.0, 10, "Licence to marry in the district." },
            { "TRN-020", "Blue Badge (Disabled Parking)", "Transport", 10.0, 21, "Parking concession for eligible applicants." },
        };
        for (Object[] r : p)
            s.add("service", "code", r[0], "name", r[1], "department", r[2], "fee", s.money((Double) r[3]), "sla_days", r[4], "description", r[5], "active", 1);
        String[][] o = { { "Civic Centre", "Leeds", "1 Civic Square" }, { "Northside Service Point", "Manchester", "88 North Road" }, { "Harbour Office", "Bristol", "4 Quay Street" },
                { "Town Hall", "London", "10 Market Place" } };
        for (String[] r : o) s.add("office", "name", r[0], "city", r[1], "address", r[2], "office_label", r[0] + ", " + r[1]);
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> svc = s.store.jdbc().queryForList("SELECT id, fee FROM gov_service WHERE active = 1");
        List<Map<String, Object>> offices = s.store.jdbc().queryForList("SELECT id FROM gov_office");
        if (svc.isEmpty()) return;
        String[] st = { "SUBMITTED", "IN_REVIEW", "INFO_REQUESTED", "APPROVED", "ISSUED", "REJECTED" };
        for (int i = 0; i < st.length; i++) {
            Map<String, Object> sv = s.pick(svc);
            s.add("application", "username", u, "created_at", s.minutesAgo(60 * 24 * (i + 1) * 3), "status", st[i], "ref_no", "GOV-" + LocalDate.now().getYear() + "-" + s.code("", 6),
                    "service_id", sv.get("id"), "applicant_name", u, "details", "Application submitted through the online portal.", "fee", sv.get("fee"),
                    "fee_paid", "SUBMITTED".equals(st[i]) ? "NO" : "YES", "decision_note", "INFO_REQUESTED".equals(st[i]) ? "Please provide supporting evidence." : null);
        }
        if (!offices.isEmpty()) {
            LocalDate d = LocalDate.now().plusDays(7);
            while (d.getDayOfWeek().getValue() >= 6) d = d.plusDays(1);
            s.add("appointment", "username", u, "status", "BOOKED", "office_id", offices.get(0).get("id"), "appt_on", java.sql.Date.valueOf(d), "purpose", "Identity check for application");
        }
    }
}
