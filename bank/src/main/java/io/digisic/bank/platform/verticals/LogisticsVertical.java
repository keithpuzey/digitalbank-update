package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiShip: quote and book shipments, track them by number, and follow the event timeline as depots scan the parcel. */
@Component
public class LogisticsVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("logistics", "DigiShip", "Logistics", "fa-truck", "#f9a825", "#a36a00")
                .look("side", "ship", "tracker")
                .tagline("Ship, track and deliver parcels")
                .intro("Book a shipment with a priced service level, then follow it through pickup, transit and delivery as depot scans add to its timeline.")
                .highlight("Service level pricing", "Tracking number lookup", "Event timeline", "Exception handling");

        v.entity(EntityDef.catalog("service", "log_service", "Service", "Services", "fa-rocket")
                .text("name", "Name").req().len(80)
                .select("speed", "Speed", "ECONOMY", "STANDARD", "EXPRESS", "OVERNIGHT").req()
                .money("base_fee", "Base fee").req()
                .money("per_kg", "Per kg").req()
                .intf("eta_days", "Delivery days").req().range(1, 60)
                .area("description", "Description").len(300).hide()
                .grid().title("name").badge("speed").price("base_fee")
                .search("name", "description").facets("speed")
                .list("name", "speed", "base_fee", "per_kg", "eta_days")
                .cta("Ship with this service", "fa-cube", "shipment", "service_id").order("eta_days DESC"));

        v.entity(EntityDef.catalog("depot", "log_depot", "Depot", "Depots", "fa-building")
                .text("code", "Code").req().len(10).text("city", "City").req().len(80).text("country", "Country").req().len(60)
                .text("depot_label", "Label").req().len(100)
                .title("depot_label").list("code", "city", "country").adminOnlyCreate().order("country, city"));

        v.entity(EntityDef.record("shipment", "log_shipment", "Shipment", "Shipments", "fa-cube").view("tickets")
                .statuses("CREATED", "PICKED_UP", "IN_TRANSIT", "OUT_FOR_DELIVERY", "DELIVERED", "EXCEPTION", "CANCELLED")
                .text("tracking_no", "Tracking number").sys()
                .ref("service_id", "Service", "service", "name").req()
                .ref("origin_id", "From depot", "depot", "depot_label").req()
                .ref("destination_id", "To depot", "depot", "depot_label").req()
                .text("recipient", "Recipient").req().len(120)
                .dec("weight_kg", "Weight (kg)").req()
                .intf("parcels", "Parcels").req().range(1, 50).def("1")
                .money("cost", "Cost").sys()
                .date("eta_on", "Estimated delivery").sys()
                .text("contents", "Contents").len(200)
                .title("tracking_no")
                .list("tracking_no", "service_id", "origin_id", "destination_id", "cost", "eta_on", "status")
                .revenue("cost").createLabel("Create a shipment")
                .action("cancel", "Cancel shipment", "fa-ban", "danger", "CANCELLED", "CREATED")
                .adminAction("pickup", "Scan: picked up", "fa-hand-paper-o", "info", "PICKED_UP", "CREATED")
                .adminAction("transit", "Scan: in transit", "fa-exchange", "info", "IN_TRANSIT", "PICKED_UP", "EXCEPTION")
                .adminAction("out", "Scan: out for delivery", "fa-truck", "primary", "OUT_FOR_DELIVERY", "IN_TRANSIT")
                .adminAction("deliver", "Scan: delivered", "fa-check", "success", "DELIVERED", "OUT_FOR_DELIVERY")
                .adminAction("exception", "Report exception", "fa-exclamation-triangle", "warning", "EXCEPTION", "PICKED_UP", "IN_TRANSIT", "OUT_FOR_DELIVERY")
                .child("event", "shipment_id", "Tracking timeline"));

        v.entity(EntityDef.catalog("event", "log_event", "Tracking event", "Tracking events", "fa-history")
                .ref("shipment_id", "Shipment", "shipment", "tracking_no")
                .datetime("created_at", "When").text("status", "Status").text("location", "Location").text("note", "Note")
                .list("created_at", "status", "location", "note").systemOnly().hidden().order("created_at DESC, id DESC"));

        v.lookup("shipment", "tracking_no", "Track a parcel");

        v.kpi("Services", "fa-rocket", "SELECT COUNT(*) FROM log_service")
         .kpi("In transit", "fa-truck", "SELECT COUNT(*) FROM log_shipment WHERE status IN ('PICKED_UP','IN_TRANSIT','OUT_FOR_DELIVERY')")
         .kpi("Exceptions", "fa-exclamation-triangle", "SELECT COUNT(*) FROM log_shipment WHERE status = 'EXCEPTION'")
         .kpiMoney("Shipping revenue", "fa-money", "SELECT COALESCE(SUM(cost),0) FROM log_shipment WHERE status <> 'CANCELLED'")
         .myKpi("My shipments", "fa-cube", "SELECT COUNT(*) FROM log_shipment WHERE username = ?");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if (!"shipment".equals(e.key)) return;
        if (HookUtil.l(v.get("origin_id")) == HookUtil.l(v.get("destination_id")))
            throw new PlatformException("The origin and destination depots must be different.");
        BigDecimal w = HookUtil.bd(v.get("weight_kg"));
        if (w.signum() <= 0 || w.compareTo(new BigDecimal("1000")) > 0) throw new PlatformException("Weight must be between 0.1 and 1000 kg.");
        Map<String, Object> svc = HookUtil.row(c, "service", HookUtil.l(v.get("service_id")));
        BigDecimal cost = HookUtil.bd(svc.get("base_fee")).add(HookUtil.bd(svc.get("per_kg")).multiply(w));
        v.put("cost", HookUtil.round(cost));
        v.put("eta_on", java.sql.Date.valueOf(LocalDate.now().plusDays(HookUtil.i(svc.get("eta_days")))));
        v.put("tracking_no", HookUtil.ref("DS", 10));
    }

    @Override
    public void afterCreate(Ctx c, EntityDef e, long id, Map<String, Object> v) {
        if ("shipment".equals(e.key)) addEvent(c, id, "CREATED", depotCity(c, v.get("origin_id")), "Shipping label created");
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if (!"shipment".equals(e.key)) return;
        String status = (String) rec.get("status");
        String loc = depotCity(c, "DELIVERED".equals(status) || "OUT_FOR_DELIVERY".equals(status) ? rec.get("destination_id") : rec.get("origin_id"));
        String note = switch (status) {
            case "PICKED_UP" -> "Collected from sender";
            case "IN_TRANSIT" -> "Departed facility";
            case "OUT_FOR_DELIVERY" -> "With courier for delivery today";
            case "DELIVERED" -> "Delivered and signed for";
            case "EXCEPTION" -> "Delivery exception - address check required";
            case "CANCELLED" -> "Cancelled by customer";
            default -> a.label;
        };
        addEvent(c, HookUtil.l(rec.get("id")), status, loc, note);
    }

    private static String depotCity(Ctx c, Object depotId) {
        Map<String, Object> d = HookUtil.row(c, "depot", HookUtil.l(depotId));
        return d == null ? "" : d.get("city") + ", " + d.get("country");
    }

    private static void addEvent(Ctx c, long shipmentId, String status, String location, String note) {
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("shipment_id", shipmentId);
        ev.put("created_at", new java.sql.Timestamp(System.currentTimeMillis()));
        ev.put("status", status);
        ev.put("location", location);
        ev.put("note", note);
        c.store.insert(c.vertical.entity("event"), ev);
    }

    @Override
    public void seed(Seeder s) {
        Object[][] svc = {
            { "Economy Ground", "ECONOMY", 4.50, 0.80, 7, "Lowest cost, best for non-urgent parcels." },
            { "Standard", "STANDARD", 6.90, 1.20, 4, "Reliable 3-5 day delivery." },
            { "Express", "EXPRESS", 12.50, 2.10, 2, "Delivered in 1-2 working days." },
            { "Overnight Priority", "OVERNIGHT", 24.00, 3.50, 1, "Next working day by 10:30." },
        };
        for (Object[] r : svc)
            s.add("service", "name", r[0], "speed", r[1], "base_fee", s.money((Double) r[2]), "per_kg", s.money((Double) r[3]), "eta_days", r[4], "description", r[5]);
        String[][] dep = { { "LHR", "London", "United Kingdom" }, { "MAN", "Manchester", "United Kingdom" }, { "CDG", "Paris", "France" }, { "FRA", "Frankfurt", "Germany" },
                { "AMS", "Amsterdam", "Netherlands" }, { "JFK", "New York", "United States" }, { "ORD", "Chicago", "United States" }, { "SIN", "Singapore", "Singapore" },
                { "SYD", "Sydney", "Australia" }, { "DXB", "Dubai", "United Arab Emirates" } };
        for (String[] d : dep) s.add("depot", "code", d[0], "city", d[1], "country", d[2], "depot_label", d[0] + " - " + d[1] + " hub");
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> svc = s.store.jdbc().queryForList("SELECT id, base_fee, per_kg, eta_days FROM log_service");
        List<Map<String, Object>> depots = s.store.jdbc().queryForList("SELECT id, city, country FROM log_depot");
        if (svc.isEmpty() || depots.size() < 2) return;
        String[] statuses = { "DELIVERED", "OUT_FOR_DELIVERY", "IN_TRANSIT", "PICKED_UP", "CREATED", "EXCEPTION" };
        String[] flow = { "CREATED", "PICKED_UP", "IN_TRANSIT", "OUT_FOR_DELIVERY", "DELIVERED" };
        for (int i = 0; i < statuses.length; i++) {
            Map<String, Object> sv = s.pick(svc);
            Map<String, Object> from = depots.get(s.rnd.nextInt(depots.size())), to = from;
            while (to == from) to = depots.get(s.rnd.nextInt(depots.size()));
            BigDecimal w = s.money(0.5 + s.rnd.nextInt(180) / 10.0);
            long id = s.add("shipment", "username", u, "created_at", s.minutesAgo(60 * 24 * (i + 1)), "status", statuses[i], "tracking_no", s.code("DS", 10),
                    "service_id", sv.get("id"), "origin_id", from.get("id"), "destination_id", to.get("id"), "recipient", "Sample Recipient " + (i + 1),
                    "weight_kg", w, "parcels", 1, "cost", s.money(HookUtil.bd(sv.get("base_fee")).add(HookUtil.bd(sv.get("per_kg")).multiply(w))),
                    "eta_on", s.day(HookUtil.i(sv.get("eta_days")) - i), "contents", s.pick(List.of("Books", "Clothing", "Electronics", "Documents", "Gift")));
            int steps = "EXCEPTION".equals(statuses[i]) ? 3 : java.util.Arrays.asList(flow).indexOf(statuses[i]) + 1;
            for (int k = 0; k < steps; k++)
                s.add("event", "shipment_id", id, "created_at", s.minutesAgo(60 * 24 * (i + 1) - k * 240), "status", flow[k],
                        "location", from.get("city") + ", " + from.get("country"), "note", "Scan event " + (k + 1));
            if ("EXCEPTION".equals(statuses[i]))
                s.add("event", "shipment_id", id, "created_at", s.minutesAgo(60), "status", "EXCEPTION", "location", to.get("city") + ", " + to.get("country"),
                        "note", "Delivery exception - address check required");
        }
    }
}
