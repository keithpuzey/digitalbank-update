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

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("health", "DigiHealth", "Healthcare", "fa-heartbeat", "#c2185b", "#7b0f39")
                .look("side", "health", "health")
                .tagline("Patients, doctors and pharmacists on one platform")
                .intro("Healthcare demo with three scenarios: a patient books visits and manages prescriptions, a doctor runs the clinic and issues prescriptions, and a pharmacist dispenses them and manages stock. All patient data is synthetic.")
                .highlight("Patient, Doctor and Pharmacist scenarios", "Slot-based appointment booking", "Prescription lifecycle across three roles", "Medicine stock control");

        v.role(new VerticalDef.Role("patient", "Patient", "fa-user", "Book visits, manage prescriptions, view results")
                .intro("Find a provider, book an open slot, request prescription refills, collect medicines and view your lab results.")
                .highlight("Provider search by specialty", "Slot-based booking", "Refill requests", "Lab results with flags"));
        v.role(new VerticalDef.Role("doctor", "Doctor", "fa-user-md", "Run your clinic: visits, refills and prescriptions")
                .intro("Work through today's appointments for all patients, check in and complete visits, review refill requests, issue prescriptions and review flagged lab results.")
                .highlight("Appointment schedule for all patients", "Complete visits and mark no-shows", "Approve or deny refills", "Issue prescriptions", "Manage availability"));
        v.role(new VerticalDef.Role("pharmacist", "Pharmacist", "fa-plus-square", "Dispense prescriptions and manage stock")
                .intro("Dispense approved prescriptions, see which ones are ready for collection and keep the stock of medicines in order.")
                .highlight("Dispensing queue", "Stock checks on dispense", "Low stock alerts", "Restock medicines"));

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
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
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
        long slotId = HookUtil.l(v.get("slot_id"));
        Map<String, Object> slot = HookUtil.row(c, "slot", slotId);
        int ok = c.jdbc.update("UPDATE health_slot SET status = 'BOOKED' WHERE id = ? AND status = 'AVAILABLE'", slotId);
        if (ok != 1) throw new PlatformException("That slot has just been taken. Please choose another.");
        v.put("provider_id", slot.get("provider_id"));
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("appointment".equals(e.key) && "cancel".equals(a.key))
            c.jdbc.update("UPDATE health_slot SET status = 'AVAILABLE' WHERE id = ?", rec.get("slot_id"));
    }

    @Override
    public void beforeAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a, Map<String, Object> sets) {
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

    @Override
    public void seed(Seeder s) {
        seedCatalogue(s);
        ensureClinicData(s);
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
    }
}
