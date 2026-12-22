package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiForge: parts catalogue, production work orders that move through the shop floor and quality check, and machine downtime incidents. */
@Component
public class ManufacturingVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("manufacturing", "DigiForge", "Manufacturing", "fa-industry", "#ef6c00", "#8a3b00")
                .look("side", "forge", "dashboard")
                .tagline("Parts, production orders and the shop floor")
                .intro("Order parts for production, follow each work order through release, production and quality check, and report machine downtime. All data is synthetic.")
                .highlight("Parts catalogue with stock", "Work order lifecycle", "Quality check and rework", "Machine downtime incidents");

        v.entity(EntityDef.catalog("part", "mfg_part", "Part", "Parts", "fa-cogs")
                .text("sku", "SKU").req().len(20)
                .text("name", "Name").req().len(100)
                .select("category", "Category", "Fasteners", "Bearings", "Motors", "Sensors", "Hydraulics", "Raw material").req()
                .money("unit_price", "Unit price").req()
                .intf("stock", "In stock").req().range(0, 100000)
                .intf("lead_time_days", "Lead time (days)").req().range(0, 365)
                .area("description", "Description").len(300).hide()
                .grid().title("name").subtitle("sku").badge("category").price("unit_price")
                .search("sku", "name", "description").facets("category")
                .list("sku", "name", "category", "unit_price", "stock", "lead_time_days")
                .cta("Create a work order", "fa-clipboard", "workorder", "part_id").order("category, name"));

        v.entity(EntityDef.catalog("machine", "mfg_machine", "Machine", "Machines", "fa-wrench")
                .text("name", "Name").req().len(100)
                .text("line_name", "Production line").len(60)
                .select("status", "Status", "RUNNING", "IDLE", "MAINTENANCE").req()
                .intf("output_per_hour", "Output per hour").req().range(0, 100000)
                .title("name").list("name", "line_name", "status", "output_per_hour").facets("status")
                .search("name", "line_name")
                .cta("Report an issue", "fa-exclamation-triangle", "incident", "machine_id").order("line_name, name"));

        v.entity(EntityDef.record("workorder", "mfg_workorder", "Work order", "Work orders", "fa-clipboard").view("board")
                .statuses("PLANNED", "IN_PRODUCTION", "QUALITY_CHECK", "COMPLETED", "CANCELLED")
                .text("order_no", "Order no.").sys()
                .ref("part_id", "Part", "part", "name").req()
                .intf("quantity", "Quantity").req().range(1, 10000)
                .date("due_date", "Due date").req()
                .select("priority", "Priority", "Standard", "Rush").req()
                .area("notes", "Notes").len(300)
                .money("total", "Order value").sys()
                .title("order_no").list("order_no", "part_id", "quantity", "due_date", "priority", "total", "status")
                .revenue("total").createLabel("Create a work order")
                .action("release", "Release to production", "fa-play", "primary", "IN_PRODUCTION", "PLANNED")
                .action("qc", "Send to quality check", "fa-search", "info", "QUALITY_CHECK", "IN_PRODUCTION")
                .action("pass", "Pass quality check", "fa-check", "success", "COMPLETED", "QUALITY_CHECK")
                .action("rework", "Fail - rework", "fa-undo", "warning", "IN_PRODUCTION", "QUALITY_CHECK")
                .action("cancel", "Cancel", "fa-ban", "danger", "CANCELLED", "PLANNED"));

        v.entity(EntityDef.record("incident", "mfg_incident", "Machine incident", "Incidents", "fa-exclamation-triangle").view("board")
                .statuses("REPORTED", "IN_PROGRESS", "RESOLVED")
                .ref("machine_id", "Machine", "machine", "name").req()
                .select("issue_type", "Issue", "Breakdown", "Quality drift", "Overheating", "Planned maintenance", "Safety").req()
                .area("description", "What happened?").len(400)
                .list("id", "machine_id", "issue_type", "status", "created_at").createLabel("Report an incident")
                .action("start", "Start repair", "fa-wrench", "primary", "IN_PROGRESS", "REPORTED")
                .action("resolve", "Mark resolved", "fa-check", "success", "RESOLVED", "IN_PROGRESS"));

        v.kpi("Parts", "fa-cogs", "SELECT COUNT(*) FROM mfg_part")
         .kpi("Machines running", "fa-wrench", "SELECT COUNT(*) FROM mfg_machine WHERE status = 'RUNNING'")
         .kpi("In production", "fa-play", "SELECT COUNT(*) FROM mfg_workorder WHERE status IN ('IN_PRODUCTION','QUALITY_CHECK')")
         .kpi("Open incidents", "fa-exclamation-triangle", "SELECT COUNT(*) FROM mfg_incident WHERE status <> 'RESOLVED'")
         .myKpi("My open work orders", "fa-clipboard", "SELECT COUNT(*) FROM mfg_workorder WHERE username = ? AND status NOT IN ('COMPLETED','CANCELLED')")
         .myKpiMoney("My order value", "fa-money", "SELECT COALESCE(SUM(total),0) FROM mfg_workorder WHERE username = ? AND status <> 'CANCELLED'");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if (!"workorder".equals(e.key)) return;
        Map<String, Object> part = HookUtil.row(c, "part", HookUtil.l(v.get("part_id")));
        Object due = v.get("due_date");
        if (due instanceof java.sql.Date d && d.toLocalDate().isBefore(LocalDate.now())) throw new PlatformException("The due date cannot be in the past.");
        BigDecimal total = HookUtil.bd(part.get("unit_price")).multiply(BigDecimal.valueOf(HookUtil.i(v.get("quantity"))));
        if ("Rush".equals(v.get("priority"))) total = total.multiply(new BigDecimal("1.15"));
        v.put("order_no", HookUtil.ref("WO-", 6));
        v.put("total", HookUtil.round(total));
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("workorder".equals(e.key) && "pass".equals(a.key))
            c.jdbc.update("UPDATE mfg_part SET stock = stock + ? WHERE id = ?", rec.get("quantity"), rec.get("part_id"));
    }

    @Override
    public void seed(Seeder s) {
        Object[][] p = {
            { "FAS-M6-100", "M6 hex bolt (box of 100)", "Fasteners", 14.50, 420, 3 }, { "FAS-M8-050", "M8 flange nut (box of 50)", "Fasteners", 11.20, 380, 3 },
            { "FAS-RIV-500", "Blind rivets 4mm (box of 500)", "Fasteners", 32.00, 150, 5 }, { "BRG-6204", "Deep groove bearing 6204", "Bearings", 9.80, 260, 7 },
            { "BRG-TAP-30", "Tapered roller bearing 30mm", "Bearings", 24.60, 90, 10 }, { "BRG-LIN-16", "Linear guide bearing 16mm", "Bearings", 41.90, 55, 14 },
            { "MOT-SRV-750", "Servo motor 750W", "Motors", 389.00, 24, 21 }, { "MOT-STP-NEMA23", "Stepper motor NEMA 23", "Motors", 46.50, 70, 10 },
            { "MOT-AC-1500", "AC induction motor 1.5kW", "Motors", 275.00, 18, 28 }, { "SEN-PRX-M12", "Inductive proximity sensor M12", "Sensors", 18.75, 200, 5 },
            { "SEN-TMP-PT100", "PT100 temperature probe", "Sensors", 22.40, 120, 7 }, { "SEN-ENC-1024", "Rotary encoder 1024 ppr", "Sensors", 64.00, 45, 14 },
            { "HYD-CYL-50", "Hydraulic cylinder 50mm bore", "Hydraulics", 212.00, 30, 21 }, { "HYD-PMP-10", "Gear pump 10cc", "Hydraulics", 158.00, 26, 21 },
            { "HYD-HOS-2M", "High pressure hose 2m", "Hydraulics", 37.50, 140, 7 }, { "RAW-AL-6061", "Aluminium 6061 bar stock (1m)", "Raw material", 28.00, 310, 4 },
            { "RAW-ST-304", "Stainless steel 304 sheet 1.5mm", "Raw material", 72.00, 85, 9 }, { "RAW-PLA-ABS", "ABS pellets (25kg)", "Raw material", 96.00, 40, 12 },
        };
        for (Object[] r : p)
            s.add("part", "sku", r[0], "name", r[1], "category", r[2], "unit_price", s.money((Double) r[3]), "stock", r[4], "lead_time_days", r[5],
                    "description", r[1] + ". Certified, traceable batches.");
        Object[][] m = {
            { "CNC Mill A1", "Machining", "RUNNING", 18 }, { "CNC Lathe B2", "Machining", "RUNNING", 24 }, { "Press Brake C1", "Fabrication", "IDLE", 40 },
            { "Laser Cutter C2", "Fabrication", "RUNNING", 55 }, { "Injection Moulder D1", "Moulding", "RUNNING", 120 }, { "Assembly Robot E1", "Assembly", "MAINTENANCE", 90 },
        };
        for (Object[] r : m) s.add("machine", "name", r[0], "line_name", r[1], "status", r[2], "output_per_hour", r[3]);
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> parts = s.store.jdbc().queryForList("SELECT id, unit_price FROM mfg_part ORDER BY id");
        List<Map<String, Object>> machines = s.store.jdbc().queryForList("SELECT id FROM mfg_machine ORDER BY id");
        if (parts.isEmpty() || machines.isEmpty()) return;
        String[] st = { "PLANNED", "IN_PRODUCTION", "QUALITY_CHECK", "COMPLETED", "COMPLETED" };
        String[] pr = { "Standard", "Rush", "Standard", "Standard", "Rush" };
        for (int i = 0; i < st.length; i++) {
            Map<String, Object> part = parts.get(s.rnd.nextInt(parts.size()));
            int qty = 20 * s.between(1, 25);
            BigDecimal total = HookUtil.bd(part.get("unit_price")).multiply(BigDecimal.valueOf(qty));
            if ("Rush".equals(pr[i])) total = total.multiply(new BigDecimal("1.15"));
            s.add("workorder", "username", u, "created_at", s.minutesAgo(60 * 24 * (i * 3 + 1)), "status", st[i], "order_no", s.code("WO-", 6), "part_id", part.get("id"),
                    "quantity", qty, "due_date", s.day(5 + i * 4), "priority", pr[i], "notes", "Sample order for the demo.", "total", HookUtil.round(total));
        }
        s.add("incident", "username", u, "created_at", s.minutesAgo(60 * 6), "status", "REPORTED", "machine_id", machines.get(0).get("id"), "issue_type", "Overheating",
                "description", "Spindle temperature alarm during the night shift.");
        s.add("incident", "username", u, "created_at", s.minutesAgo(60 * 24 * 4), "status", "RESOLVED", "machine_id", machines.get(1).get("id"), "issue_type", "Quality drift",
                "description", "Parts coming off slightly oversize; tool offset corrected.");
    }
}
