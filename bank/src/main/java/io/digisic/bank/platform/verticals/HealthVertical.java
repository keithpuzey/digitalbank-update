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
                .tagline("Find a provider, book visits, manage prescriptions")
                .intro("Patient portal demo: find a provider, book an open slot, request prescription refills and view lab results. All patient data is synthetic.")
                .highlight("Provider search by specialty", "Slot-based appointment booking", "Prescription refill requests", "Lab results with flags");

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
                .cta("Book an appointment", "fa-calendar-plus-o", "appointment", "provider_id").order("name"));

        v.entity(EntityDef.catalog("slot", "health_slot", "Appointment slot", "Slots", "fa-clock-o")
                .ref("provider_id", "Provider", "provider", "name").req()
                .text("slot_label", "Label").req().len(120)
                .datetime("slot_time", "Time").req()
                .select("status", "Status", "AVAILABLE", "BOOKED").req()
                .title("slot_label").list("slot_label", "slot_time", "status").order("slot_time").adminOnlyCreate());

        v.entity(EntityDef.record("appointment", "health_appointment", "Appointment", "Appointments", "fa-calendar-check-o")
                .statuses("SCHEDULED", "CHECKED_IN", "COMPLETED", "CANCELLED", "NO_SHOW")
                .ref("provider_id", "Provider", "provider", "name").sys()
                .ref("slot_id", "Appointment slot", "slot", "slot_label").req().where("status = 'AVAILABLE'")
                .select("visit_type", "Visit type", "In person", "Video", "Phone").req()
                .area("reason", "Reason for visit").req().len(400)
                .list("id", "provider_id", "slot_id", "visit_type", "status")
                .createLabel("Book an appointment")
                .action("cancel", "Cancel", "fa-ban", "danger", "CANCELLED", "SCHEDULED")
                .action("checkin", "Check in", "fa-sign-in", "primary", "CHECKED_IN", "SCHEDULED")
                .adminAction("complete", "Complete visit", "fa-check", "success", "COMPLETED", "CHECKED_IN")
                .adminAction("noshow", "Mark no-show", "fa-user-times", "warning", "NO_SHOW", "SCHEDULED"));

        v.entity(EntityDef.record("prescription", "health_prescription", "Prescription", "Prescriptions", "fa-medkit")
                .statuses("ACTIVE", "REFILL_REQUESTED", "EXPIRED")
                .text("medication", "Medication").req().len(100)
                .text("dosage", "Dosage").len(100)
                .intf("refills_left", "Refills left").req().range(0, 12)
                .text("prescriber", "Prescriber").len(100)
                .text("pharmacy", "Pharmacy").len(100)
                .list("medication", "dosage", "refills_left", "pharmacy", "status").systemOnly()
                .action("refill", "Request refill", "fa-refresh", "primary", "REFILL_REQUESTED", "ACTIVE")
                .adminAction("approve", "Approve refill", "fa-check", "success", "ACTIVE", "REFILL_REQUESTED")
                .adminAction("deny", "Deny refill", "fa-times", "danger", "EXPIRED", "REFILL_REQUESTED"));

        v.entity(EntityDef.record("lab_result", "health_lab_result", "Lab result", "Lab results", "fa-flask")
                .text("test_name", "Test").req().len(100)
                .dec("result_value", "Result")
                .text("unit", "Unit").len(20)
                .text("ref_range", "Reference range").len(40)
                .select("flag", "Flag", "NORMAL", "HIGH", "LOW").req()
                .date("taken_on", "Taken on")
                .title("test_name").list("test_name", "result_value", "unit", "ref_range", "flag", "taken_on").systemOnly());

        v.kpi("Providers", "fa-user-md", "SELECT COUNT(*) FROM health_provider")
         .kpi("Open slots", "fa-clock-o", "SELECT COUNT(*) FROM health_slot WHERE status = 'AVAILABLE'")
         .kpi("Appointments", "fa-calendar-check-o", "SELECT COUNT(*) FROM health_appointment WHERE status <> 'CANCELLED'")
         .myKpi("My upcoming visits", "fa-calendar", "SELECT COUNT(*) FROM health_appointment WHERE username = ? AND status IN ('SCHEDULED','CHECKED_IN')")
         .myKpi("My active prescriptions", "fa-medkit", "SELECT COUNT(*) FROM health_prescription WHERE username = ? AND status = 'ACTIVE'");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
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
    }

    @Override
    public void reconcile(Ctx c) {
        c.jdbc.update("UPDATE health_slot SET status = CASE WHEN EXISTS (SELECT 1 FROM health_appointment a WHERE a.slot_id = health_slot.id "
                + "AND a.status <> 'CANCELLED') THEN 'BOOKED' ELSE 'AVAILABLE' END");
    }

    @Override
    public void seed(Seeder s) {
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

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> slots = s.store.jdbc().queryForList("SELECT id, provider_id FROM health_slot WHERE status = 'AVAILABLE'");
        String[] st = { "SCHEDULED", "CHECKED_IN", "COMPLETED", "CANCELLED" };
        for (int i = 0; i < st.length && !slots.isEmpty(); i++) {
            Map<String, Object> slot = slots.remove(s.rnd.nextInt(slots.size()));
            if (!"CANCELLED".equals(st[i])) s.store.jdbc().update("UPDATE health_slot SET status = 'BOOKED' WHERE id = ?", slot.get("id"));
            s.add("appointment", "username", u, "created_at", s.minutesAgo((i + 1) * 60 * 24), "status", st[i], "provider_id", slot.get("provider_id"),
                    "slot_id", slot.get("id"), "visit_type", s.pick(List.of("In person", "Video", "Phone")), "reason", s.pick(List.of("Annual check-up", "Follow-up visit", "New symptoms", "Medication review")));
        }
        Object[][] rx = { { "Atorvastatin", "20 mg once daily", 3 }, { "Metformin", "500 mg twice daily", 5 }, { "Salbutamol inhaler", "2 puffs as needed", 0 }, { "Vitamin D3", "1000 IU daily", 2 } };
        String[] rxStatus = { "ACTIVE", "ACTIVE", "ACTIVE", "REFILL_REQUESTED" };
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
