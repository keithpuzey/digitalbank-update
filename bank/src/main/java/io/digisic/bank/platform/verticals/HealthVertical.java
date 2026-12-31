package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiHealth: provider search, appointment booking on real slots, prescriptions with refills and lab results. All data is synthetic. */
@Component
public class HealthVertical implements VerticalModule {

    @org.springframework.beans.factory.annotation.Autowired private ExternalServices ext;
    @org.springframework.beans.factory.annotation.Autowired private DemoFlags flags;

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("health", "DigiHealth", "Healthcare", "fa-heartbeat", "#c2185b", "#7b0f39")
                .look("side", "health", "health")
                .tagline("Patients, doctors, pharmacists and billing on one platform")
                .intro("Healthcare demo with four scenarios: a patient books visits, manages prescriptions and pays medical bills, a doctor runs the clinic and issues prescriptions, a pharmacist dispenses them and manages stock, and a billing officer handles statements and payment plans. All patient data is synthetic.")
                .highlight("Patient, Doctor, Pharmacist and Billing scenarios", "Slot-based appointment booking", "Prescription lifecycle across three roles", "Real-time co-pay estimates with insurer eligibility", "Itemised statements and split-payment plans");

        v.role(new VerticalDef.Role("patient", "Patient", "fa-user", "Book visits, manage prescriptions, view results")
                .intro("Find a provider, book an open slot, request prescription refills, collect medicines and view your lab results.")
                .highlight("Provider search by specialty", "Slot-based booking", "Refill requests", "Lab results with flags", "Co-pay estimates", "Itemised statements and payment plans"));
        v.role(new VerticalDef.Role("doctor", "Doctor", "fa-user-md", "Run your clinic: visits, refills and prescriptions")
                .intro("Work through today's appointments for all patients, check in and complete visits, review refill requests, issue prescriptions and review flagged lab results.")
                .highlight("Appointment schedule for all patients", "Complete visits and mark no-shows", "Approve or deny refills", "Issue prescriptions", "Manage availability"));
        v.role(new VerticalDef.Role("pharmacist", "Pharmacist", "fa-plus-square", "Dispense prescriptions and manage stock")
                .intro("Dispense approved prescriptions, see which ones are ready for collection and keep the stock of medicines in order.")
                .highlight("Dispensing queue", "Stock checks on dispense", "Low stock alerts", "Restock medicines"));

        v.role(new VerticalDef.Role("billing", "Billing officer", "fa-file-text-o", "Statements, disputes and payment plans")
                .intro("See every patient's statements and payment plans, resolve disputes, write off balances, chase late instalments and keep the price list up to date.")
                .highlight("All statements and plans", "Resolve disputes", "Write off balances", "Mark instalments overdue", "Manage the price list and cover"));

        v.entity(EntityDef.catalog("provider", "health_provider", "Provider", "Providers", "fa-user-md")
                .text("name", "Name").req().len(100)
                .select("specialty", "Specialty", "General Practice", "Cardiology", "Dermatology", "Paediatrics", "Orthopaedics", "Psychiatry", "Ophthalmology").req()
                .text("clinic", "Clinic").len(100)
                .text("city", "City").len(60)
                .dec("rating", "Rating")
                .flag("accepting_new", "Accepting new patients").def("1")
                .area("bio", "About").len(400).hide()
                .grid().title("name").subtitle("clinic").badge("specialty")
                .search("name", "clinic", "city", "bio").facets("specialty")
                .list("name", "specialty", "clinic", "city", "rating", "accepting_new")
                .child("slot", "provider_id", "Upcoming slots")
                .cta("Book an appointment", "fa-calendar-plus-o", "appointment", "provider_id").ctaFor("patient")
                .onlyFor("patient", "doctor").order("name"));

        v.entity(EntityDef.catalog("slot", "health_slot", "Appointment slot", "Slots", "fa-clock-o")
                .ref("provider_id", "Provider", "provider", "name").req()
                .text("slot_label", "Label").req().len(120)
                .datetime("slot_time", "Time").req()
                .select("status", "Status", "AVAILABLE", "BOOKED").req()
                .title("slot_label").list("slot_label", "slot_time", "status").order("slot_time").adminOnlyCreate()
                .editableBy("doctor").onlyFor("doctor").createLabel("Add availability"));

        v.entity(EntityDef.catalog("medication", "health_medication", "Medicine", "Stock", "fa-cubes")
                .select("name", "Medicine", "Amlodipine", "Amoxicillin", "Atorvastatin", "Azithromycin", "Cetirizine", "Ciprofloxacin", "Citalopram", "Clopidogrel", "Codeine", "Diazepam", "Doxycycline", "Fluoxetine", "Furosemide", "Gabapentin", "Hydrocortisone cream", "Ibuprofen", "Insulin glargine", "Levothyroxine", "Lisinopril", "Loratadine", "Losartan", "Metformin", "Metoprolol", "Omeprazole", "Paracetamol", "Prednisolone", "Ramipril", "Salbutamol inhaler", "Sertraline", "Simvastatin", "Vitamin D3", "Warfarin").req()
                .select("strength", "Strength", "0.5 mg", "1 mg", "2 mg", "5 mg", "10 mg", "20 mg", "25 mg", "40 mg", "50 mg", "75 mg", "100 mg", "150 mg", "200 mg", "250 mg", "400 mg", "500 mg", "625 mg", "1 g", "50 mcg", "100 mcg", "1000 IU", "1% cream", "100 units/ml")
                .select("form", "Form", "Tablet", "Capsule", "Inhaler", "Liquid", "Cream", "Injection").req()
                .intf("stock", "In stock").req().range(0, 5000)
                .intf("reorder_level", "Reorder level").req().range(0, 1000)
                .title("name").list("name", "strength", "form", "stock", "reorder_level").search("name")
                .adminOnlyCreate().editableBy("pharmacist").onlyFor("pharmacist").createLabel("Add medicine")
                .intro("Medicines in stock. Edit a line to restock it.").order("name"));

        v.entity(EntityDef.record("appointment", "health_appointment", "Appointment", "Appointments", "fa-calendar-check-o").view("agenda")
                .statuses("SCHEDULED", "CHECKED_IN", "COMPLETED", "CANCELLED", "NO_SHOW")
                .ref("provider_id", "Provider", "provider", "name").sys()
                .ref("slot_id", "Appointment slot", "slot", "slot_label").req().where("status = 'AVAILABLE'")
                .select("visit_type", "Visit type", "In person", "Video", "Phone").req()
                .area("reason", "Reason for visit").req().len(400)
                .list("username", "provider_id", "slot_id", "visit_type", "status")
                .userLabel("Patient").createdBy("patient").viewAll("doctor").onlyFor("patient", "doctor")
                .createLabel("Book an appointment")
                .action("cancel", "Cancel", "fa-ban", "danger", "CANCELLED", "SCHEDULED")
                .action("checkin", "Check in", "fa-sign-in", "primary", "CHECKED_IN", "SCHEDULED")
                .staffAction("doctor", "complete", "Complete visit", "fa-check", "success", "COMPLETED", "CHECKED_IN")
                .staffAction("doctor", "noshow", "Mark no-show", "fa-user-times", "warning", "NO_SHOW", "SCHEDULED")
                .cta("Issue prescription", "fa-medkit", "prescription", "appointment_id").ctaFor("doctor"));

        v.entity(EntityDef.record("prescription", "health_prescription", "Prescription", "Prescriptions", "fa-medkit").view("cards")
                .statuses("ACTIVE", "REFILL_REQUESTED", "APPROVED", "READY_TO_COLLECT", "REJECTED", "EXPIRED")
                .ref("appointment_id", "Appointment", "appointment", "reason").req().where("status IN ('CHECKED_IN','COMPLETED')")
                .selectFrom("medication", "Medication", "SELECT name FROM health_medication ORDER BY name", "Atorvastatin", "Metformin", "Lisinopril").req()
                .select("dosage", "Dosage", "1 tablet once daily", "1 tablet twice daily", "1 tablet three times daily", "2 tablets twice daily", "1 capsule once daily", "1 capsule twice daily", "2 puffs as needed", "1 puff twice daily", "5 ml twice daily", "10 ml three times daily", "Apply thinly twice daily", "1 injection weekly", "1000 IU daily", "10 mg once daily", "20 mg once daily", "40 mg once daily", "50 mg once daily", "50 mcg once daily", "100 mg once daily", "200 mg three times daily", "250 mg three times daily", "250 mg three times daily for 7 days", "500 mg twice daily", "500 mg three times daily", "As directed by your doctor")
                .intf("refills_left", "Refills left").req().range(0, 12)
                .selectFrom("prescriber", "Prescriber", "SELECT name FROM health_provider ORDER BY name", "Dr Amelia Hart")
                .select("pharmacy", "Pharmacy", "Corner Pharmacy", "Harbour Health Pharmacy", "MediPlus Pharmacy", "CityCare Pharmacy", "Greenfield Chemist", "Riverside Dispensary", "Hospital Outpatient Pharmacy")
                .list("username", "medication", "dosage", "refills_left", "pharmacy", "status")
                .userLabel("Patient").createdBy("doctor").viewAll("doctor", "pharmacist").createLabel("Issue prescription")
                .action("refill", "Request refill", "fa-refresh", "primary", "REFILL_REQUESTED", "ACTIVE")
                .action("collect", "Confirm collected", "fa-check-circle", "success", "ACTIVE", "READY_TO_COLLECT")
                .staffAction("doctor", "approve", "Approve refill", "fa-check", "success", "APPROVED", "REFILL_REQUESTED")
                .staffAction("doctor", "deny", "Deny refill", "fa-times", "danger", "REJECTED", "REFILL_REQUESTED")
                .staffAction("pharmacist", "dispense", "Dispense", "fa-medkit", "success", "READY_TO_COLLECT", "APPROVED")
                .staffAction("pharmacist", "reject", "Cannot supply", "fa-ban", "danger", "REJECTED", "APPROVED"));

        v.entity(EntityDef.record("lab_result", "health_lab_result", "Lab result", "Lab results", "fa-flask").view("cards")
                .text("test_name", "Test").req().len(100)
                .dec("result_value", "Result")
                .text("unit", "Unit").len(20)
                .text("ref_range", "Reference range").len(40)
                .select("flag", "Flag", "NORMAL", "HIGH", "LOW").req()
                .date("taken_on", "Taken on")
                .title("test_name").list("username", "test_name", "result_value", "unit", "ref_range", "flag", "taken_on").systemOnly()
                .userLabel("Patient").viewAll("doctor").onlyFor("patient", "doctor"));


        // ---- Patient billing and insurance eligibility
        v.entity(EntityDef.catalog("service", "health_service", "Service", "Price list", "fa-list-alt")
                .text("code", "Code").req().len(20)
                .text("name", "Service").req().len(100)
                .select("category", "Category", "Consultation", "Laboratory", "Imaging", "Procedure", "Vaccination").req()
                .money("price", "Price").req()
                .flag("copay_applies", "Flat co-pay applies").def("0")
                .title("name").list("code", "name", "category", "price", "copay_applies").search("code", "name").facets("category")
                .cta("Estimate my cost", "fa-calculator", "estimate", "service_id").ctaFor("patient")
                .adminOnlyCreate().editableBy("billing").onlyFor("patient", "billing").createLabel("Add a service")
                .intro("What each service costs before insurance. Choose Estimate my cost to see your share.").order("category, name"));

        v.entity(EntityDef.record("coverage", "health_coverage", "Insurance cover", "My insurance", "fa-shield").view("cards")
                .statuses("ACTIVE", "LAPSED")
                .text("insurer", "Insurer").len(60)
                .text("plan", "Plan").len(60)
                .text("member_id", "Member ID").len(30)
                .money("copay", "Visit co-pay")
                .money("deductible", "Annual deductible")
                .money("deductible_met", "Deductible met so far")
                .intf("coinsurance_pct", "Co-insurance (your %)")
                .title("plan").list("username", "insurer", "plan", "member_id", "copay", "deductible", "deductible_met", "coinsurance_pct", "status")
                .systemOnly().userLabel("Patient").viewAll("billing").onlyFor("patient", "billing")
                .staffAction("billing", "lapse", "Mark cover lapsed", "fa-ban", "danger", "LAPSED", "ACTIVE")
                .staffAction("billing", "reinstate", "Reinstate cover", "fa-check", "success", "ACTIVE", "LAPSED"));

        v.entity(EntityDef.record("estimate", "health_estimate", "Cost estimate", "Cost estimates", "fa-calculator").view("cards")
                .statuses("ESTIMATED", "DISMISSED")
                .ref("service_id", "Service", "service", "name").req()
                .money("price", "Price before insurance").sys()
                .money("adjustment", "Insurer discount").sys()
                .money("copay", "Co-pay").sys()
                .money("deductible_applied", "Towards your deductible").sys()
                .money("coinsurance", "Co-insurance").sys()
                .money("insurer_pays", "Insurer pays").sys()
                .money("patient_pays", "You pay").sys()
                .text("eligibility_ref", "Eligibility check").sys().len(40)
                .text("note", "Note").sys().len(200)
                .list("username", "service_id", "price", "insurer_pays", "patient_pays", "status", "created_at")
                .userLabel("Patient").createdBy("patient").viewAll("billing").onlyFor("patient", "billing")
                .createLabel("Estimate my cost")
                .action("dismiss", "Dismiss", "fa-times", "warning", "DISMISSED", "ESTIMATED"));

        v.entity(EntityDef.record("statement", "health_statement", "Medical statement", "Statements", "fa-file-text-o")
                .statuses("ISSUED", "PART_PAID", "ON_PLAN", "PAID", "DISPUTED", "WRITTEN_OFF")
                .text("statement_no", "Statement no.").sys().len(20)
                .ref("appointment_id", "Visit", "appointment", "reason").sys()
                .date("issued_on", "Issued on").sys()
                .date("due_on", "Due on").sys()
                .money("total_charges", "Total charges").sys()
                .money("adjustments", "Insurer discount").sys()
                .money("insurer_paid", "Insurer paid").sys()
                .money("patient_total", "Your share").sys()
                .money("paid_amount", "Paid so far").sys()
                .money("balance", "Balance due").sys()
                .area("notes", "Notes").sys().len(200)
                .title("statement_no").list("username", "statement_no", "issued_on", "total_charges", "insurer_paid", "patient_total", "balance", "status")
                .child("statement_line", "statement_id", "Itemised charges")
                .systemOnly().userLabel("Patient").viewAll("billing").onlyFor("patient", "billing").revenue("patient_total")
                .action("pay", "Pay balance in full", "fa-credit-card", "success", "PAID", "ISSUED", "PART_PAID")
                .action("dispute", "Dispute a charge", "fa-flag", "warning", "DISPUTED", "ISSUED", "PART_PAID")
                .cta("Set up a payment plan", "fa-calendar", "payment_plan", "statement_id").ctaFor("patient")
                .staffAction("billing", "resolve", "Resolve dispute", "fa-check", "primary", "ISSUED", "DISPUTED")
                .staffAction("billing", "writeoff", "Write off balance", "fa-eraser", "danger", "WRITTEN_OFF", "ISSUED", "PART_PAID", "DISPUTED"));

        v.entity(EntityDef.catalog("statement_line", "health_statement_line", "Statement line", "Statement lines", "fa-list")
                .ref("statement_id", "Statement", "statement", "statement_no").sys()
                .text("code", "Code").len(20)
                .text("description", "Description").req().len(120)
                .intf("qty", "Qty").req().range(1, 99)
                .money("charge", "Charge")
                .money("adjustment", "Insurer discount")
                .money("insurer_paid", "Insurer paid")
                .money("patient_amount", "Your share")
                .title("description").list("description", "charge", "insurer_paid", "patient_amount").systemOnly().hidden().order("id"));

        v.entity(EntityDef.record("payment_plan", "health_payment_plan", "Payment plan", "Payment plans", "fa-calendar").view("cards")
                .statuses("ACTIVE", "COMPLETED", "CANCELLED")
                .text("plan_no", "Plan no.").sys().len(20)
                .ref("statement_id", "Statement", "statement", "statement_no").req().where("balance > 0 AND status IN ('ISSUED','PART_PAID')")
                .select("installments", "Number of monthly instalments", "2", "3", "4", "6", "9", "12").req().def("3")
                .money("total", "Amount to spread").sys()
                .money("installment_amount", "Instalment").sys()
                .date("next_due", "Next instalment due").sys()
                .title("plan_no").list("username", "plan_no", "statement_id", "installments", "installment_amount", "total", "next_due", "status")
                .child("installment", "plan_id", "Instalments")
                .userLabel("Patient").createdBy("patient").viewAll("billing").onlyFor("patient", "billing").createLabel("Set up a payment plan")
                .action("cancel", "Cancel plan", "fa-ban", "danger", "CANCELLED", "ACTIVE"));

        v.entity(EntityDef.record("installment", "health_installment", "Instalment", "Instalments", "fa-money").view("agenda")
                .statuses("DUE", "PAID", "OVERDUE", "CANCELLED")
                .ref("plan_id", "Plan", "payment_plan", "plan_no").sys()
                .ref("statement_id", "Statement", "statement", "statement_no").sys()
                .intf("seq", "Instalment").sys()
                .date("due_on", "Due on").sys()
                .money("amount", "Amount").sys()
                .date("paid_on", "Paid on").sys()
                .text("auth_code", "Authorisation").sys().len(40)
                .list("seq", "due_on", "amount", "status", "paid_on")
                .systemOnly().userLabel("Patient").viewAll("billing").onlyFor("patient", "billing")
                .action("pay", "Pay instalment", "fa-credit-card", "success", "PAID", "DUE", "OVERDUE")
                .staffAction("billing", "overdue", "Mark overdue", "fa-clock-o", "warning", "OVERDUE", "DUE"));

        v.kpi("Providers", "fa-user-md", "SELECT COUNT(*) FROM health_provider").forRole("patient")
         .kpi("Open slots", "fa-clock-o", "SELECT COUNT(*) FROM health_slot WHERE status = 'AVAILABLE'").forRole("patient")
         .myKpi("My upcoming visits", "fa-calendar", "SELECT COUNT(*) FROM health_appointment WHERE username = ? AND status IN ('SCHEDULED','CHECKED_IN')").forRole("patient")
         .myKpi("My active prescriptions", "fa-medkit", "SELECT COUNT(*) FROM health_prescription WHERE username = ? AND status = 'ACTIVE'").forRole("patient")
         .myKpi("Ready to collect", "fa-shopping-bag", "SELECT COUNT(*) FROM health_prescription WHERE username = ? AND status = 'READY_TO_COLLECT'").forRole("patient");
        v.kpi("Upcoming appointments", "fa-calendar", "SELECT COUNT(*) FROM health_appointment WHERE status IN ('SCHEDULED','CHECKED_IN')").forRole("doctor")
         .kpi("Waiting to be seen", "fa-clock-o", "SELECT COUNT(*) FROM health_appointment WHERE status = 'CHECKED_IN'").forRole("doctor")
         .kpi("Refill requests", "fa-refresh", "SELECT COUNT(*) FROM health_prescription WHERE status = 'REFILL_REQUESTED'").forRole("doctor")
         .kpi("Flagged lab results", "fa-flask", "SELECT COUNT(*) FROM health_lab_result WHERE flag <> 'NORMAL'").forRole("doctor")
         .kpi("Open slots", "fa-calendar-plus-o", "SELECT COUNT(*) FROM health_slot WHERE status = 'AVAILABLE'").forRole("doctor");
        v.kpi("To dispense", "fa-medkit", "SELECT COUNT(*) FROM health_prescription WHERE status = 'APPROVED'").forRole("pharmacist")
         .kpi("Ready to collect", "fa-shopping-bag", "SELECT COUNT(*) FROM health_prescription WHERE status = 'READY_TO_COLLECT'").forRole("pharmacist")
         .kpi("Low stock lines", "fa-exclamation-triangle", "SELECT COUNT(*) FROM health_medication WHERE stock <= reorder_level").forRole("pharmacist")
         .kpi("Out of stock", "fa-ban", "SELECT COUNT(*) FROM health_medication WHERE stock = 0").forRole("pharmacist");

        v.myKpiMoney("Balance to pay", "fa-file-text-o", "SELECT COALESCE(SUM(balance), 0) FROM health_statement WHERE username = ? AND status IN ('ISSUED','PART_PAID','ON_PLAN')").forRole("patient")
         .myKpi("Instalments due", "fa-calendar", "SELECT COUNT(*) FROM health_installment WHERE username = ? AND status IN ('DUE','OVERDUE')").forRole("patient");
        v.kpiMoney("Outstanding balances", "fa-file-text-o", "SELECT COALESCE(SUM(balance), 0) FROM health_statement WHERE status IN ('ISSUED','PART_PAID','ON_PLAN','DISPUTED')").forRole("billing")
         .kpi("Open statements", "fa-file-text-o", "SELECT COUNT(*) FROM health_statement WHERE status IN ('ISSUED','PART_PAID')").forRole("billing")
         .kpi("Disputed", "fa-flag", "SELECT COUNT(*) FROM health_statement WHERE status = 'DISPUTED'").forRole("billing")
         .kpi("Active payment plans", "fa-calendar", "SELECT COUNT(*) FROM health_payment_plan WHERE status = 'ACTIVE'").forRole("billing")
         .kpi("Overdue instalments", "fa-clock-o", "SELECT COUNT(*) FROM health_installment WHERE status = 'OVERDUE'").forRole("billing");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if ("estimate".equals(e.key)) { estimate(c, v); return; }
        if ("payment_plan".equals(e.key)) { planCreate(c, v); return; }
        if ("prescription".equals(e.key)) {
            Map<String, Object> appt = HookUtil.row(c, "appointment", HookUtil.l(v.get("appointment_id")));
            v.put("username", appt.get("username"));
            v.put("status", "APPROVED");
            if (v.get("prescriber") == null || v.get("prescriber").toString().isBlank()) v.put("prescriber", c.username);
            return;
        }
        if ("medication".equals(e.key)) {
            Integer dup = c.jdbc.queryForObject("SELECT COUNT(*) FROM health_medication WHERE LOWER(name) = LOWER(?) AND COALESCE(strength, '') = COALESCE(?, '') AND form = ?",
                    Integer.class, v.get("name"), v.get("strength"), v.get("form"));
            if (dup != null && dup > 0) throw new PlatformException(v.get("name") + " " + (v.get("strength") == null ? "" : v.get("strength") + " ") + "(" + v.get("form") + ") is already in stock. Edit that line to restock it.");
            return;
        }
        if (!"appointment".equals(e.key)) return;
        if (!c.admin) flags.failIf(c.username, "health", "slot-taken", "That slot has just been taken. Please choose another time.");
        if (!c.admin) ext.checkEligibility("health", c.username, "APPT-" + c.username + "-" + v.get("slot_id"));   // insurer eligibility check
        long slotId = HookUtil.l(v.get("slot_id"));
        Map<String, Object> slot = HookUtil.row(c, "slot", slotId);
        int ok = c.jdbc.update("UPDATE health_slot SET status = 'BOOKED' WHERE id = ? AND status = 'AVAILABLE'", slotId);
        if (ok != 1) throw new PlatformException("That slot has just been taken. Please choose another.");
        v.put("provider_id", slot.get("provider_id"));
    }

    @Override
    public void afterCreate(Ctx c, EntityDef e, long id, Map<String, Object> values) {
        if (!"payment_plan".equals(e.key)) return;
        buildInstallments(c.store, c.vertical, id, HookUtil.l(values.get("statement_id")), String.valueOf(values.get("username")), HookUtil.bd(values.get("total")),
                Integer.parseInt(String.valueOf(values.get("installments"))), ((java.sql.Date) values.get("next_due")).toLocalDate());
        c.jdbc.update("UPDATE health_statement SET status = 'ON_PLAN' WHERE id = ?", values.get("statement_id"));
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("appointment".equals(e.key) && "cancel".equals(a.key))
            c.jdbc.update("UPDATE health_slot SET status = 'AVAILABLE' WHERE id = ?", rec.get("slot_id"));
        if ("appointment".equals(e.key) && "complete".equals(a.key)) {
            Integer have = c.jdbc.queryForObject("SELECT COUNT(*) FROM health_statement WHERE appointment_id = ?", Integer.class, rec.get("id"));
            if (have == null || have == 0) issueForVisit(c.store, c.vertical, rec, 0);
        } else if ("statement".equals(e.key)) {
            if ("writeoff".equals(a.key) || "pay".equals(a.key)) cancelPlans(c, HookUtil.l(rec.get("id")));
        } else if ("payment_plan".equals(e.key) && "cancel".equals(a.key)) {
            c.jdbc.update("UPDATE health_installment SET status = 'CANCELLED' WHERE plan_id = ? AND status IN ('DUE','OVERDUE')", rec.get("id"));
            revertStatement(c, HookUtil.l(rec.get("statement_id")));
        } else if ("installment".equals(e.key) && "pay".equals(a.key)) {
            long stmt = HookUtil.l(rec.get("statement_id")), plan = HookUtil.l(rec.get("plan_id"));
            c.jdbc.update("UPDATE health_statement SET paid_amount = COALESCE(paid_amount, 0) + ?, balance = CASE WHEN balance - ? < 0 THEN 0 ELSE balance - ? END WHERE id = ?",
                    rec.get("amount"), rec.get("amount"), rec.get("amount"), stmt);
            Integer left = c.jdbc.queryForObject("SELECT COUNT(*) FROM health_installment WHERE plan_id = ? AND status IN ('DUE','OVERDUE')", Integer.class, plan);
            if (left == null || left == 0) {
                c.jdbc.update("UPDATE health_payment_plan SET status = 'COMPLETED', next_due = NULL WHERE id = ?", plan);
                c.jdbc.update("UPDATE health_statement SET status = 'PAID', balance = 0 WHERE id = ?", stmt);
            } else {
                java.sql.Date next = c.jdbc.queryForObject("SELECT MIN(due_on) FROM health_installment WHERE plan_id = ? AND status IN ('DUE','OVERDUE')", java.sql.Date.class, plan);
                c.jdbc.update("UPDATE health_payment_plan SET next_due = ? WHERE id = ?", next, plan);
            }
        }
    }

    /** Stops any live plan on a statement that has been paid in full or written off. */
    private static void cancelPlans(Ctx c, long statementId) {
        c.jdbc.update("UPDATE health_installment SET status = 'CANCELLED' WHERE statement_id = ? AND status IN ('DUE','OVERDUE')", statementId);
        c.jdbc.update("UPDATE health_payment_plan SET status = 'CANCELLED' WHERE statement_id = ? AND status = 'ACTIVE'", statementId);
    }

    /** After a plan is cancelled the statement is open again for whatever has not been paid. */
    private static void revertStatement(Ctx c, long statementId) {
        c.jdbc.update("UPDATE health_statement SET status = CASE WHEN COALESCE(paid_amount, 0) > 0 THEN 'PART_PAID' ELSE 'ISSUED' END WHERE id = ? AND status = 'ON_PLAN'", statementId);
    }

    @Override
    public void beforeAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a, Map<String, Object> sets) {
        String owner = String.valueOf(rec.get("username"));
        if ("statement".equals(e.key) && "pay".equals(a.key)) {
            ext.authorizePayment("health", String.valueOf(rec.get("statement_no")), HookUtil.bd(rec.get("balance")), owner);
            sets.put("paid_amount", rec.get("patient_total")); sets.put("balance", BigDecimal.ZERO.setScale(2));
        } else if ("statement".equals(e.key) && "dispute".equals(a.key)) {
            sets.put("notes", "Patient disputes a charge on this statement.");
        } else if ("statement".equals(e.key) && "writeoff".equals(a.key)) {
            sets.put("balance", BigDecimal.ZERO.setScale(2)); sets.put("notes", "Balance written off by " + c.username + ".");
        } else if ("statement".equals(e.key) && "resolve".equals(a.key)) {
            sets.put("notes", "Dispute resolved by " + c.username + ".");
        } else if ("installment".equals(e.key) && "pay".equals(a.key)) {
            Integer earlier = c.jdbc.queryForObject("SELECT COUNT(*) FROM health_installment WHERE plan_id = ? AND status IN ('DUE','OVERDUE') AND seq < ?", Integer.class, rec.get("plan_id"), rec.get("seq"));
            if (earlier != null && earlier > 0) throw new PlatformException("An earlier instalment is still unpaid. Please pay that one first.");
            String code = ext.authorizePayment("health", "INST-" + rec.get("id"), HookUtil.bd(rec.get("amount")), owner);
            sets.put("paid_on", java.sql.Date.valueOf(java.time.LocalDate.now())); sets.put("auth_code", code);
        }
        if ("prescription".equals(e.key) && "refill".equals(a.key) && HookUtil.i(rec.get("refills_left")) < 1)
            throw new PlatformException("No refills left - please book an appointment to renew this prescription.");
        if ("prescription".equals(e.key) && "approve".equals(a.key))
            sets.put("refills_left", Math.max(0, HookUtil.i(rec.get("refills_left")) - 1));
        if ("prescription".equals(e.key) && "dispense".equals(a.key)) {
            List<Map<String, Object>> med = c.jdbc.queryForList("SELECT id, stock FROM health_medication WHERE LOWER(name) = LOWER(?)", rec.get("medication"));
            if (!med.isEmpty()) {
                int ok = c.jdbc.update("UPDATE health_medication SET stock = stock - 1 WHERE id = ? AND stock > 0", med.get(0).values().iterator().next());
                if (ok != 1) throw new PlatformException(rec.get("medication") + " is out of stock. Restock it under Stock, or choose Cannot supply.");
            }
        }
    }

    @Override
    public void reconcile(Ctx c) {
        c.jdbc.update("UPDATE health_slot SET status = CASE WHEN EXISTS (SELECT 1 FROM health_appointment a WHERE a.slot_id = health_slot.id "
                + "AND a.status <> 'CANCELLED') THEN 'BOOKED' ELSE 'AVAILABLE' END");
    }


    // ------------------------------------------------------------ billing

    private static final Object[][] SERVICES = {
        { "99213", "Office visit - standard", "Consultation", 120.00, 1 }, { "99214", "Office visit - extended", "Consultation", 185.00, 1 },
        { "99203", "New patient consultation", "Consultation", 210.00, 1 }, { "99442", "Telehealth consultation", "Consultation", 95.00, 1 },
        { "92014", "Eye examination", "Consultation", 150.00, 1 }, { "85025", "Full blood count", "Laboratory", 42.00, 0 },
        { "80061", "Lipid panel", "Laboratory", 58.00, 0 }, { "83036", "HbA1c test", "Laboratory", 46.00, 0 },
        { "93000", "ECG (12-lead)", "Procedure", 85.00, 0 }, { "17000", "Skin lesion removal", "Procedure", 230.00, 0 },
        { "71046", "Chest X-ray", "Imaging", 140.00, 0 }, { "72148", "MRI lower back", "Imaging", 890.00, 0 },
        { "90471", "Vaccination", "Vaccination", 60.00, 0 } };

    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    /** Splits a price between insurer and patient. Returns adjustment, co-pay, deductible, co-insurance, insurer pays, patient pays. */
    private static BigDecimal[] split(BigDecimal price, boolean copayService, boolean covered, BigDecimal copay, BigDecimal deductibleLeft, int coinsurancePct) {
        BigDecimal z = BigDecimal.ZERO.setScale(2);
        if (!covered) return new BigDecimal[] { z, z, z, z, z, price.setScale(2) };
        BigDecimal allowed = HookUtil.round(price.multiply(new BigDecimal("0.85")));
        BigDecimal adjustment = price.subtract(allowed).setScale(2);
        BigDecimal cp = z, ded = z, coins = z, patient;
        if (copayService) { cp = copay.min(allowed).setScale(2); patient = cp; }
        else {
            ded = allowed.min(deductibleLeft.max(BigDecimal.ZERO)).setScale(2);
            coins = HookUtil.round(allowed.subtract(ded).multiply(BigDecimal.valueOf(coinsurancePct)).divide(BigDecimal.valueOf(100)));
            patient = ded.add(coins);
        }
        return new BigDecimal[] { adjustment, cp, ded, coins, allowed.subtract(patient).setScale(2), patient.setScale(2) };
    }

    /** The patient's insurance, created with sample values the first time it is needed. */
    private static Map<String, Object> coverageOf(EntityStore store, VerticalDef vd, String user) {
        List<Map<String, Object>> rows = store.jdbc().queryForList("SELECT * FROM health_coverage WHERE username = ? ORDER BY id DESC", user);
        if (!rows.isEmpty()) return rows.get(0);
        int h = Math.abs(user.hashCode());
        String[][] plans = { { "Northstar Health", "Northstar Silver" }, { "Bluebird Care", "Bluebird Flex" }, { "Evergreen Mutual", "Evergreen Standard" }, { "Summit Health Plan", "Summit Select" } };
        Map<String, Object> v = new java.util.LinkedHashMap<>();
        v.put("username", user); v.put("status", "ACTIVE"); v.put("insurer", plans[h % 4][0]); v.put("plan", plans[h % 4][1]);
        v.put("member_id", "MB" + (1000000 + h % 8999999)); v.put("copay", BigDecimal.valueOf(20 + 5 * (h % 3)).setScale(2));
        v.put("deductible", BigDecimal.valueOf(1000 + 500 * (h % 3)).setScale(2)); v.put("deductible_met", BigDecimal.valueOf(150 + 50 * (h % 4)).setScale(2));
        v.put("coinsurance_pct", 20);
        store.insert(vd.entity("coverage"), v);
        return store.jdbc().queryForList("SELECT * FROM health_coverage WHERE username = ? ORDER BY id DESC", user).get(0);
    }

    /** Real-time cost estimate: asks the insurer's eligibility service, then works out the insurer and patient shares. */
    private void estimate(Ctx c, Map<String, Object> v) {
        Map<String, Object> svc = HookUtil.row(c, "service", HookUtil.l(v.get("service_id")));
        if (svc == null) throw new PlatformException("That service could not be found.");
        String user = String.valueOf(v.getOrDefault("username", c.username));
        Map<String, Object> cov = coverageOf(c.store, c.vertical, user);
        boolean covered = "ACTIVE".equals(cov.get("status")) && !flags.isOn(user, "health", "coverage-lapsed");
        String ref = "none";
        if (covered && !c.admin) {
            Map<String, Object> el = ext.checkEligibility("health", user, "EST-" + user + "-" + svc.get("id"));
            ref = String.valueOf(el.get("id"));
        }
        BigDecimal price = HookUtil.bd(svc.get("price"));
        BigDecimal left = HookUtil.bd(cov.get("deductible")).subtract(HookUtil.bd(cov.get("deductible_met")));
        BigDecimal[] r = split(price, HookUtil.i(svc.get("copay_applies")) == 1, covered, HookUtil.bd(cov.get("copay")), left, HookUtil.i(cov.get("coinsurance_pct")));
        v.put("price", price.setScale(2)); v.put("adjustment", r[0]); v.put("copay", r[1]); v.put("deductible_applied", r[2]); v.put("coinsurance", r[3]);
        v.put("insurer_pays", r[4]); v.put("patient_pays", r[5]); v.put("eligibility_ref", ref);
        v.put("note", covered ? "Based on your " + cov.get("plan") + " plan. Final cost depends on the claim."
                : "No active cover found, so the self-pay price is shown.");
    }

    /** Validates a payment plan request and works out the instalments. */
    private void planCreate(Ctx c, Map<String, Object> v) {
        Map<String, Object> st = HookUtil.row(c, "statement", HookUtil.l(v.get("statement_id")));
        if (st == null || (!c.admin && !"billing".equals(c.role) && !c.username.equals(st.get("username")))) throw new PlatformException("That statement could not be found.");
        BigDecimal bal = HookUtil.bd(st.get("balance"));
        if (bal.signum() <= 0 || !List.of("ISSUED", "PART_PAID").contains(String.valueOf(st.get("status"))))
            throw new PlatformException("There is nothing to spread on this statement.");
        Integer live = c.jdbc.queryForObject("SELECT COUNT(*) FROM health_payment_plan WHERE statement_id = ? AND status = 'ACTIVE'", Integer.class, st.get("id"));
        if (live != null && live > 0) throw new PlatformException("This statement already has an active payment plan.");
        int n = Integer.parseInt(String.valueOf(v.get("installments")));
        BigDecimal each = bal.divide(BigDecimal.valueOf(n), 2, java.math.RoundingMode.CEILING);
        if (each.compareTo(BigDecimal.valueOf(25)) < 0) throw new PlatformException("The smallest instalment is 25.00. Choose fewer instalments for a balance of " + bal + ".");
        v.put("username", st.get("username")); v.put("plan_no", HookUtil.ref("PP-", 6)); v.put("total", bal); v.put("installment_amount", each);
        v.put("next_due", java.sql.Date.valueOf(java.time.LocalDate.now().plusDays(7)));
    }

    private static void buildInstallments(EntityStore store, VerticalDef vd, long planId, long statementId, String user, BigDecimal total, int n, java.time.LocalDate first) {
        BigDecimal each = total.divide(BigDecimal.valueOf(n), 2, java.math.RoundingMode.FLOOR);
        for (int i = 1; i <= n; i++) {
            Map<String, Object> r = new java.util.LinkedHashMap<>();
            r.put("username", user); r.put("plan_id", planId); r.put("statement_id", statementId); r.put("seq", i);
            r.put("due_on", java.sql.Date.valueOf(first.plusMonths(i - 1)));
            r.put("amount", i == n ? total.subtract(each.multiply(BigDecimal.valueOf(n - 1))).setScale(2) : each);
            r.put("status", "DUE");
            store.insert(vd.entity("installment"), r);
        }
    }

    /** Statement for a completed visit: the consultation plus the usual extras for the specialty. */
    private static void issueForVisit(EntityStore store, VerticalDef vd, Map<String, Object> appt, int daysAgo) {
        String specialty = "";
        try { specialty = store.jdbc().queryForObject("SELECT specialty FROM health_provider WHERE id = ?", String.class, appt.get("provider_id")); } catch (RuntimeException ignore) { }
        String consult = "In person".equals(appt.get("visit_type")) ? "99213" : "99442";
        List<String> codes = new java.util.ArrayList<>(List.of(consult));
        switch (specialty == null ? "" : specialty) {
            case "Cardiology" -> codes.add("93000");
            case "Dermatology" -> codes.add("17000");
            case "Ophthalmology" -> { codes.set(0, "92014"); }
            case "Orthopaedics" -> codes.add("71046");
            case "General Practice" -> { codes.add("85025"); codes.add("80061"); }
            default -> { }
        }
        issueStatement(store, vd, String.valueOf(appt.get("username")), HookUtil.l(appt.get("id")), codes, daysAgo);
    }

    /** Builds an itemised statement, working the insurer and patient shares line by line and using up the deductible as it goes. */
    private static long issueStatement(EntityStore store, VerticalDef vd, String user, Long apptId, List<String> codes, int daysAgo) {
        Map<String, Object> cov = coverageOf(store, vd, user);
        boolean covered = "ACTIVE".equals(cov.get("status"));
        BigDecimal left = HookUtil.bd(cov.get("deductible")).subtract(HookUtil.bd(cov.get("deductible_met"))).max(BigDecimal.ZERO);
        BigDecimal charges = BigDecimal.ZERO, adj = BigDecimal.ZERO, ins = BigDecimal.ZERO, pat = BigDecimal.ZERO, usedDed = BigDecimal.ZERO;
        List<Object[]> lines = new java.util.ArrayList<>();
        for (String code : codes) {
            List<Map<String, Object>> sv = store.jdbc().queryForList("SELECT * FROM health_service WHERE code = ?", code);
            if (sv.isEmpty()) continue;
            Map<String, Object> svc = sv.get(0);
            BigDecimal price = HookUtil.bd(svc.get("price"));
            BigDecimal[] r = split(price, HookUtil.i(svc.get("copay_applies")) == 1, covered, HookUtil.bd(cov.get("copay")), left, HookUtil.i(cov.get("coinsurance_pct")));
            left = left.subtract(r[2]); usedDed = usedDed.add(r[2]);
            charges = charges.add(price); adj = adj.add(r[0]); ins = ins.add(r[4]); pat = pat.add(r[5]);
            lines.add(new Object[] { code, svc.get("name"), price, r[0], r[4], r[5] });
        }
        java.time.LocalDate issued = java.time.LocalDate.now().minusDays(daysAgo);
        Map<String, Object> st = new java.util.LinkedHashMap<>();
        st.put("username", user); st.put("created_at", java.sql.Timestamp.valueOf(issued.atTime(9, 0))); st.put("statement_no", HookUtil.ref("ST-", 7));
        if (apptId != null) st.put("appointment_id", apptId);
        st.put("issued_on", java.sql.Date.valueOf(issued)); st.put("due_on", java.sql.Date.valueOf(issued.plusDays(30)));
        st.put("total_charges", charges.setScale(2)); st.put("adjustments", adj.setScale(2)); st.put("insurer_paid", ins.setScale(2)); st.put("patient_total", pat.setScale(2));
        st.put("paid_amount", BigDecimal.ZERO.setScale(2)); st.put("balance", pat.setScale(2)); st.put("status", pat.signum() == 0 ? "PAID" : "ISSUED");
        st.put("notes", covered ? "Claim processed by " + cov.get("insurer") + "." : "No active cover: self-pay.");
        long id = store.insert(vd.entity("statement"), st);
        for (Object[] l : lines) {
            Map<String, Object> ln = new java.util.LinkedHashMap<>();
            ln.put("statement_id", id); ln.put("code", l[0]); ln.put("description", l[1]); ln.put("qty", 1); ln.put("charge", l[2]); ln.put("adjustment", l[3]);
            ln.put("insurer_paid", l[4]); ln.put("patient_amount", l[5]);
            store.insert(vd.entity("statement_line"), ln);
        }
        if (usedDed.signum() > 0) store.jdbc().update("UPDATE health_coverage SET deductible_met = deductible_met + ? WHERE id = ?", usedDed, cov.get("id"));
        return id;
    }

    private static void ensureServices(Seeder s) {
        Integer n = s.store.jdbc().queryForObject("SELECT COUNT(*) FROM health_service", Integer.class);
        if (n != null && n > 0) return;
        for (Object[] r : SERVICES) s.add("service", "code", r[0], "name", r[1], "category", r[2], "price", s.money((Double) r[3]), "copay_applies", r[4]);
    }

    /** Price list, cover and statements for the synthetic patients and for earlier completed visits. Safe to call repeatedly. */
    private void ensureBilling(Seeder s) {
        ensureServices(s);
        List<Map<String, Object>> done = s.store.jdbc().queryForList("SELECT * FROM health_appointment a WHERE a.status = 'COMPLETED' AND NOT EXISTS (SELECT 1 FROM health_statement t WHERE t.appointment_id = a.id)");
        for (Map<String, Object> a : done) {
            issueForVisit(s.store, s.vertical, a, 3);
        }
        // one synthetic patient already on a payment plan with an instalment overdue
        Integer plans = s.store.jdbc().queryForObject("SELECT COUNT(*) FROM health_payment_plan WHERE username = 'noah.patel'", Integer.class);
        if (plans != null && plans > 0) return;
        long st = issueStatement(s.store, s.vertical, "noah.patel", null, List.of("72148", "99214"), 75);
        makePlan(s, st, "noah.patel", 3, 1, true);
    }

    /** Creates a plan on a statement and settles the first {@code paid} instalments; the next one can be left overdue. */
    private static void makePlan(Seeder s, long statementId, String user, int n, int paid, boolean overdue) {
        Map<String, Object> st = s.store.find(s.vertical.entity("statement"), statementId);
        BigDecimal total = HookUtil.bd(st.get("balance"));
        if (total.signum() <= 0) return;
        java.time.LocalDate first = java.time.LocalDate.now().minusMonths(paid).plusDays(overdue ? -4 : 6);
        Map<String, Object> pl = new java.util.LinkedHashMap<>();
        pl.put("username", user); pl.put("plan_no", HookUtil.ref("PP-", 6)); pl.put("statement_id", statementId); pl.put("installments", String.valueOf(n));
        pl.put("total", total); pl.put("installment_amount", total.divide(BigDecimal.valueOf(n), 2, java.math.RoundingMode.CEILING)); pl.put("status", "ACTIVE");
        pl.put("next_due", java.sql.Date.valueOf(first.plusMonths(paid)));
        long plan = s.store.insert(s.vertical.entity("payment_plan"), pl);
        buildInstallments(s.store, s.vertical, plan, statementId, user, total, n, first);
        List<Map<String, Object>> rows = s.store.jdbc().queryForList("SELECT id, amount, seq FROM health_installment WHERE plan_id = ? ORDER BY seq", plan);
        BigDecimal settled = BigDecimal.ZERO;
        for (Map<String, Object> r : rows) {
            int seq = HookUtil.i(r.get("seq"));
            if (seq <= paid) {
                s.store.jdbc().update("UPDATE health_installment SET status = 'PAID', paid_on = ? WHERE id = ?", java.sql.Date.valueOf(java.time.LocalDate.now().minusDays(20L * (paid - seq + 1))), r.get("id"));
                settled = settled.add(HookUtil.bd(r.get("amount")));
            } else if (seq == paid + 1 && overdue) s.store.jdbc().update("UPDATE health_installment SET status = 'OVERDUE' WHERE id = ?", r.get("id"));
        }
        s.store.jdbc().update("UPDATE health_statement SET status = 'ON_PLAN', paid_amount = ?, balance = balance - ? WHERE id = ?", settled, settled, statementId);
    }

    @Override
    public void topUp(Seeder s) { ensureBilling(s); }

    @Override
    public void seed(Seeder s) {
        seedCatalogue(s);
        ensureClinicData(s);
        ensureBilling(s);
    }

    private void seedCatalogue(Seeder s) {
        Object[][] p = {
            { "Dr Amelia Hart", "General Practice", "Riverside Family Clinic", "Manchester", 4.8 },
            { "Dr Rajesh Patel", "General Practice", "Elm Street Surgery", "Leeds", 4.6 },
            { "Dr Sofia Marin", "Cardiology", "Heartline Centre", "London", 4.9 },
            { "Dr Oliver Chen", "Cardiology", "City Cardiac Care", "Birmingham", 4.7 },
            { "Dr Hannah Brooks", "Dermatology", "ClearSkin Clinic", "Bristol", 4.5 },
            { "Dr Imani Okafor", "Paediatrics", "Little Steps Children's Health", "London", 4.9 },
            { "Dr Lucas Meyer", "Orthopaedics", "MoveWell Orthopaedics", "Glasgow", 4.4 },
            { "Dr Priya Nair", "Psychiatry", "Mindful Care Practice", "Edinburgh", 4.8 },
            { "Dr Daniel Kim", "Ophthalmology", "Clear Vision Eye Centre", "Cardiff", 4.6 },
            { "Dr Grace Allen", "General Practice", "Parkside Medical Centre", "London", 4.7 },
        };
        DateTimeFormatter f = DateTimeFormatter.ofPattern("EEE d MMM HH:mm", Locale.ENGLISH);
        for (Object[] r : p) {
            long pid = s.add("provider", "name", r[0], "specialty", r[1], "clinic", r[2], "city", r[3], "rating", s.money((Double) r[4]),
                    "accepting_new", 1, "bio", r[0] + " has over " + s.between(5, 25) + " years of experience in " + r[1].toString().toLowerCase() + ".");
            for (int d = 1; d <= 10; d++) {
                if (java.time.LocalDate.now().plusDays(d).getDayOfWeek().getValue() >= 6) continue;
                for (int h : new int[] { 9, 10, 11, 14, 15, 16 }) {
                    if (s.rnd.nextInt(100) < 35) continue;
                    LocalDateTime t = LocalDateTime.now().plusDays(d).withHour(h).withMinute(s.rnd.nextBoolean() ? 0 : 30).withSecond(0).withNano(0);
                    s.add("slot", "provider_id", pid, "slot_label", r[0] + " - " + f.format(t), "slot_time", java.sql.Timestamp.valueOf(t), "status", "AVAILABLE");
                }
            }
        }
    }

    /** Stock list and a handful of synthetic patients so the Doctor and Pharmacist scenarios always have work to do. Safe to call repeatedly. */
    private void ensureClinicData(Seeder s) {
        if (s.store.jdbc().queryForObject("SELECT COUNT(*) FROM health_medication", Integer.class) == 0) {
            Object[][] meds = {
                { "Atorvastatin", "20 mg", "Tablet", 120, 30 }, { "Metformin", "500 mg", "Tablet", 200, 50 }, { "Salbutamol inhaler", "100 mcg", "Inhaler", 0, 10 },
                { "Vitamin D3", "1000 IU", "Capsule", 300, 60 }, { "Amoxicillin", "250 mg", "Capsule", 18, 40 }, { "Lisinopril", "10 mg", "Tablet", 90, 30 },
                { "Omeprazole", "20 mg", "Capsule", 150, 40 }, { "Sertraline", "50 mg", "Tablet", 75, 25 }, { "Levothyroxine", "50 mcg", "Tablet", 60, 25 },
                { "Ibuprofen", "200 mg", "Tablet", 400, 100 } };
            for (Object[] m : meds) s.add("medication", "name", m[0], "strength", m[1], "form", m[2], "stock", m[3], "reorder_level", m[4]);
        }
        Integer have = s.store.jdbc().queryForObject("SELECT COUNT(*) FROM health_appointment WHERE username = 'emma.wilson'", Integer.class);
        if (have != null && have > 0) return;
        List<Map<String, Object>> slots = s.store.jdbc().queryForList("SELECT id, provider_id FROM health_slot WHERE status = 'AVAILABLE'");
        if (slots.isEmpty()) return;
        String[] patients = { "emma.wilson", "james.okoro", "sofia.garcia", "liam.nguyen", "olivia.brown", "noah.patel" };
        String[] apptStatus = { "CHECKED_IN", "SCHEDULED", "COMPLETED", "CHECKED_IN", "SCHEDULED", "COMPLETED" };
        String[] reasons = { "Annual check-up", "Follow-up visit", "New symptoms", "Medication review", "Blood pressure review", "Persistent cough" };
        Object[][] rx = {
            { "Atorvastatin", "20 mg once daily", 3, "REFILL_REQUESTED" }, { "Metformin", "500 mg twice daily", 5, "APPROVED" }, { "Amoxicillin", "250 mg three times daily", 0, "APPROVED" },
            { "Salbutamol inhaler", "2 puffs as needed", 2, "APPROVED" }, { "Lisinopril", "10 mg once daily", 4, "REFILL_REQUESTED" }, { "Omeprazole", "20 mg once daily", 1, "READY_TO_COLLECT" } };
        for (int i = 0; i < patients.length && !slots.isEmpty(); i++) {
            Map<String, Object> slot = slots.remove(s.rnd.nextInt(slots.size()));
            s.store.jdbc().update("UPDATE health_slot SET status = 'BOOKED' WHERE id = ?", slot.get("id"));
            long appt = s.add("appointment", "username", patients[i], "created_at", s.minutesAgo(60 * 24 * (i + 1)), "status", apptStatus[i], "provider_id", slot.get("provider_id"),
                    "slot_id", slot.get("id"), "visit_type", s.pick(List.of("In person", "Video", "Phone")), "reason", reasons[i]);
            s.add("prescription", "username", patients[i], "created_at", s.minutesAgo(60 * 24 * 10), "status", rx[i][3], "medication", rx[i][0], "dosage", rx[i][1],
                    "refills_left", rx[i][2], "prescriber", "Dr Amelia Hart", "pharmacy", "Corner Pharmacy", "appointment_id", appt);
            boolean high = i % 2 == 0;
            s.add("lab_result", "username", patients[i], "created_at", s.minutesAgo(60 * 24 * 3), "test_name", high ? "LDL cholesterol" : "Haemoglobin",
                    "result_value", BigDecimal.valueOf(high ? 3.8 : 112.0), "unit", high ? "mmol/L" : "g/L", "ref_range", high ? "< 3.0" : "120 - 160", "flag", high ? "HIGH" : "LOW", "taken_on", s.day(-3));
        }
    }

    @Override
    public void seedUser(Seeder s, String u) {
        ensureClinicData(s);
        ensureBilling(s);
        List<Map<String, Object>> slots = s.store.jdbc().queryForList("SELECT id, provider_id FROM health_slot WHERE status = 'AVAILABLE'");
        String[] st = { "SCHEDULED", "CHECKED_IN", "COMPLETED", "CANCELLED" };
        for (int i = 0; i < st.length && !slots.isEmpty(); i++) {
            Map<String, Object> slot = slots.remove(s.rnd.nextInt(slots.size()));
            if (!"CANCELLED".equals(st[i])) s.store.jdbc().update("UPDATE health_slot SET status = 'BOOKED' WHERE id = ?", slot.get("id"));
            s.add("appointment", "username", u, "created_at", s.minutesAgo((i + 1) * 60 * 24), "status", st[i], "provider_id", slot.get("provider_id"),
                    "slot_id", slot.get("id"), "visit_type", s.pick(List.of("In person", "Video", "Phone")), "reason", s.pick(List.of("Annual check-up", "Follow-up visit", "New symptoms", "Medication review")));
        }
        Object[][] rx = { { "Atorvastatin", "20 mg once daily", 3 }, { "Metformin", "500 mg twice daily", 5 }, { "Salbutamol inhaler", "2 puffs as needed", 0 }, { "Vitamin D3", "1000 IU daily", 2 },
                { "Amoxicillin", "250 mg three times daily for 7 days", 0 } };
        String[] rxStatus = { "ACTIVE", "ACTIVE", "ACTIVE", "REFILL_REQUESTED", "READY_TO_COLLECT" };
        for (int i = 0; i < rx.length; i++)
            s.add("prescription", "username", u, "created_at", s.minutesAgo(60 * 24 * 20), "status", rxStatus[i], "medication", rx[i][0], "dosage", rx[i][1],
                    "refills_left", rx[i][2], "prescriber", "Dr Amelia Hart", "pharmacy", "Corner Pharmacy");
        Object[][] labs = { { "Total cholesterol", 4.9, "mmol/L", "< 5.2", "NORMAL" }, { "LDL cholesterol", 3.6, "mmol/L", "< 3.0", "HIGH" },
                { "HbA1c", 41.0, "mmol/mol", "< 48", "NORMAL" }, { "Haemoglobin", 118.0, "g/L", "120 - 160", "LOW" }, { "Vitamin D", 62.0, "nmol/L", "50 - 125", "NORMAL" } };
        for (Object[] l : labs)
            s.add("lab_result", "username", u, "created_at", s.minutesAgo(60 * 24 * 7), "test_name", l[0], "result_value", BigDecimal.valueOf((Double) l[1]),
                    "unit", l[2], "ref_range", l[3], "flag", l[4], "taken_on", s.day(-7));
        // billing: this visit's statement, an old paid one and one being paid off in instalments
        coverageOf(s.store, s.vertical, u);
        for (Map<String, Object> a : s.store.jdbc().queryForList("SELECT * FROM health_appointment a WHERE a.username = ? AND a.status = 'COMPLETED' AND NOT EXISTS (SELECT 1 FROM health_statement t WHERE t.appointment_id = a.id)", u))
            issueForVisit(s.store, s.vertical, a, 2);
        long old = issueStatement(s.store, s.vertical, u, null, List.of("99213", "85025", "83036"), 80);
        s.store.jdbc().update("UPDATE health_statement SET status = 'PAID', paid_amount = patient_total, balance = 0 WHERE id = ?", old);
        long plan = issueStatement(s.store, s.vertical, u, null, List.of("71046", "99214"), 40);
        makePlan(s, plan, u, 3, 1, false);
    }
}
