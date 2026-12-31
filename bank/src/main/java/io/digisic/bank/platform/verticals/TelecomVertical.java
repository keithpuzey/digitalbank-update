package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiMobile: plans and devices, SIM activation, prepaid top-ups, simulated usage and suspend/resume. */
@Component
public class TelecomVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("telecom", "DigiMobile", "Telecom", "fa-mobile", "#00897b", "#00493f")
                .look("top", "mobile", "dashboard")
                .tagline("Plans, SIMs, top-ups and devices")
                .intro("Pick a plan to activate a subscription, top up prepaid credit, watch data usage build up and order a handset.")
                .highlight("Plan comparison", "SIM activation & numbers", "Prepaid top-ups", "Usage simulation & devices");

        v.entity(EntityDef.catalog("plan", "tel_plan", "Plan", "Plans", "fa-signal")
                .text("name", "Name").req().len(80)
                .select("plan_type", "Type", "PREPAID", "POSTPAID", "SIM_ONLY").req()
                .intf("data_gb", "Data (GB)").req().range(0, 1000)
                .intf("minutes", "Minutes").req().range(0, 100000)
                .money("price_month", "Price per month").req()
                .flag("five_g", "5G")
                .area("description", "Description").len(300).hide()
                .flag("active", "On sale").def("1")
                .grid().title("name").badge("plan_type").price("price_month")
                .search("name", "description").facets("plan_type")
                .list("name", "plan_type", "data_gb", "minutes", "price_month", "five_g")
                .cta("Activate this plan", "fa-bolt", "subscription", "plan_id").order("price_month"));

        v.entity(EntityDef.catalog("device", "tel_device", "Device", "Devices", "fa-mobile")
                .text("name", "Name").req().len(100)
                .text("brand", "Brand").len(60)
                .money("price", "Price").req()
                .intf("stock", "In stock").req().range(0, 100000)
                .area("description", "Description").len(300).hide()
                .flag("active", "Available").def("1")
                .grid().title("name").subtitle("brand").price("price")
                .search("name", "brand", "description").facets("brand")
                .list("name", "brand", "price", "stock")
                .cta("Order this device", "fa-shopping-cart", "device_order", "device_id").order("name"));

        v.entity(EntityDef.record("subscription", "tel_subscription", "Subscription", "Subscriptions", "fa-mobile").view("cards")
                .statuses("ACTIVE", "SUSPENDED", "CANCELLED")
                .ref("plan_id", "Plan", "plan", "name").req().where("active = 1")
                .text("msisdn", "Phone number").sys()
                .money("balance", "Credit balance").sys()
                .intf("data_used_mb", "Data used (MB)").sys()
                .text("sim_no", "SIM number").sys()
                .title("msisdn").list("msisdn", "plan_id", "balance", "data_used_mb", "status", "created_at")
                .createLabel("Activate a plan")
                .action("simulate", "Simulate a day of usage", "fa-line-chart", "info", null, "ACTIVE")
                .action("suspend", "Suspend", "fa-pause", "warning", "SUSPENDED", "ACTIVE")
                .action("resume", "Resume", "fa-play", "success", "ACTIVE", "SUSPENDED")
                .action("cancel", "Cancel subscription", "fa-ban", "danger", "CANCELLED", "ACTIVE", "SUSPENDED")
                .child("topup", "subscription_id", "Top-ups")
                .child("usage_day", "subscription_id", "Daily usage")
                .cta("Top up", "fa-plus-circle", "topup", "subscription_id"));

        v.entity(EntityDef.record("topup", "tel_topup", "Top-up", "Top-ups", "fa-plus-circle").view("agenda")
                .statuses("COMPLETED", "FAILED")
                .ref("subscription_id", "Subscription", "subscription", "msisdn").req().where("status = 'ACTIVE'")
                .money("amount", "Amount").req().def("20")
                .select("method", "Pay with", "Card", "Bank transfer", "Voucher").req()
                .list("id", "subscription_id", "amount", "method", "status", "created_at")
                .revenue("amount").createLabel("Top up credit"));

        v.entity(EntityDef.record("usage_day", "tel_usage_day", "Usage day", "Usage", "fa-bar-chart")
                .ref("subscription_id", "Subscription", "subscription", "msisdn").sys()
                .date("usage_on", "Day").sys().intf("data_mb", "Data (MB)").sys().intf("call_min", "Calls (min)").sys().intf("sms_count", "SMS").sys()
                .title("usage_on").list("usage_on", "data_mb", "call_min", "sms_count").systemOnly().order("usage_on DESC, id DESC"));

        v.entity(EntityDef.record("device_order", "tel_device_order", "Device order", "Device orders", "fa-truck").view("cards")
                .statuses("ORDERED", "SHIPPED", "DELIVERED", "CANCELLED")
                .ref("device_id", "Device", "device", "name").req().where("active = 1 AND stock > 0")
                .text("delivery_address", "Delivery address").req().len(250).profile("address")
                .money("price", "Price").sys()
                .list("id", "device_id", "price", "status", "created_at")
                .revenue("price").createLabel("Order a device")
                .action("cancel", "Cancel order", "fa-ban", "danger", "CANCELLED", "ORDERED")
                .adminAction("ship", "Mark shipped", "fa-truck", "info", "SHIPPED", "ORDERED")
                .adminAction("deliver", "Mark delivered", "fa-check", "success", "DELIVERED", "SHIPPED"));

        v.kpi("Plans on sale", "fa-signal", "SELECT COUNT(*) FROM tel_plan WHERE active = 1")
         .kpi("Active lines", "fa-mobile", "SELECT COUNT(*) FROM tel_subscription WHERE status = 'ACTIVE'")
         .kpiMoney("Top-ups", "fa-money", "SELECT COALESCE(SUM(amount),0) FROM tel_topup WHERE status = 'COMPLETED'")
         .kpi("Data used (GB)", "fa-cloud-download", "SELECT COALESCE(SUM(data_used_mb),0)/1024 FROM tel_subscription")
         .myKpi("My lines", "fa-mobile", "SELECT COUNT(*) FROM tel_subscription WHERE username = ? AND status <> 'CANCELLED'");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        switch (e.key) {
            case "subscription": {
                Map<String, Object> plan = HookUtil.row(c, "plan", HookUtil.l(v.get("plan_id")));
                // Numbers in the 07700 900xxx range are reserved for drama/demo use.
                v.put("msisdn", "+44 7700 900" + String.format("%03d", (int) (Math.random() * 1000)));
                v.put("sim_no", HookUtil.ref("8944", 14));
                v.put("balance", "PREPAID".equals(plan.get("plan_type")) ? new BigDecimal("5.00") : BigDecimal.ZERO.setScale(2));
                v.put("data_used_mb", 0);
                break;
            }
            case "topup": {
                BigDecimal amt = HookUtil.bd(v.get("amount"));
                if (amt.compareTo(BigDecimal.ONE) < 0 || amt.compareTo(new BigDecimal("200")) > 0)
                    throw new PlatformException("Top-ups must be between $1 and $200.");
                v.put("status", "COMPLETED");
                break;
            }
            case "device_order": {
                long id = HookUtil.l(v.get("device_id"));
                Map<String, Object> d = HookUtil.row(c, "device", id);
                int ok = c.jdbc.update("UPDATE tel_device SET stock = stock - 1 WHERE id = ? AND stock > 0 AND active = 1", id);
                if (ok != 1) throw new PlatformException("Sorry, " + d.get("name") + " is out of stock.");
                v.put("price", d.get("price"));
                break;
            }
            default:
        }
    }

    @Override
    public void afterCreate(Ctx c, EntityDef e, long id, Map<String, Object> v) {
        if ("topup".equals(e.key)) c.jdbc.update("UPDATE tel_subscription SET balance = balance + ? WHERE id = ?", v.get("amount"), v.get("subscription_id"));
    }

    @Override
    public void beforeAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a, Map<String, Object> sets) {
        if ("subscription".equals(e.key) && "simulate".equals(a.key)) {
            int mb = 200 + (int) (Math.random() * 2500);
            int mins = (int) (Math.random() * 90), sms = (int) (Math.random() * 25);
            sets.put("data_used_mb", HookUtil.i(rec.get("data_used_mb")) + mb);
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("username", rec.get("username"));
            row.put("subscription_id", rec.get("id"));
            row.put("usage_on", java.sql.Date.valueOf(LocalDate.now()));
            row.put("data_mb", mb); row.put("call_min", mins); row.put("sms_count", sms);
            c.store.insert(c.vertical.entity("usage_day"), row);
        }
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("device_order".equals(e.key) && "cancel".equals(a.key)) c.jdbc.update("UPDATE tel_device SET stock = stock + 1 WHERE id = ?", rec.get("device_id"));
    }

    @Override
    public void seed(Seeder s) {
        Object[][] p = {
            { "Pay As You Go", "PREPAID", 2, 100, 10.0, 0, "Top up when you need it. No contract." },
            { "Prepaid Plus", "PREPAID", 15, 500, 15.0, 1, "Monthly bundle with 5G and rollover data." },
            { "SIM Only Lite", "SIM_ONLY", 10, 1000, 12.0, 0, "30-day rolling SIM only plan." },
            { "SIM Only Max", "SIM_ONLY", 100, 5000, 25.0, 1, "Big data allowance with 5G." },
            { "Essentials 24", "POSTPAID", 20, 2000, 22.0, 1, "24 month contract with 5G." },
            { "Unlimited Pro", "POSTPAID", 500, 100000, 45.0, 1, "Truly unlimited data, calls and texts, with 5G." },
        };
        for (Object[] r : p)
            s.add("plan", "name", r[0], "plan_type", r[1], "data_gb", r[2], "minutes", r[3], "price_month", s.money((Double) r[4]), "five_g", r[5], "description", r[6], "active", 1);
        Object[][] d = {
            { "Aurora X1", "Aurora", 799.0 }, { "Aurora X1 Mini", "Aurora", 599.0 }, { "Nova Pro 12", "Nova", 699.0 }, { "Nova Lite", "Nova", 299.0 },
            { "Pixelwave 9", "Pixelwave", 649.0 }, { "Orbit Fold", "Orbit", 1299.0 }, { "Orbit Go", "Orbit", 199.0 },
        };
        for (Object[] r : d)
            s.add("device", "name", r[0], "brand", r[1], "price", s.money((Double) r[2]), "stock", s.between(80, 500), "description", r[0] + " - unlocked, 128GB.", "active", 1);
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> plans = s.store.jdbc().queryForList("SELECT id, plan_type FROM tel_plan WHERE active = 1");
        if (plans.isEmpty()) return;
        Map<String, Object> plan = plans.get(1 % plans.size());
        long sub = s.add("subscription", "username", u, "created_at", s.minutesAgo(60 * 24 * 45), "status", "ACTIVE", "plan_id", plan.get("id"),
                "msisdn", "+44 7700 900" + String.format("%03d", s.between(0, 999)), "balance", s.money(14.5), "data_used_mb", 6400, "sim_no", s.code("8944", 14));
        for (int i = 0; i < 7; i++)
            s.add("usage_day", "username", u, "created_at", s.minutesAgo(60 * 24 * i), "subscription_id", sub, "usage_on", s.day(-i),
                    "data_mb", s.between(200, 1800), "call_min", s.between(0, 80), "sms_count", s.between(0, 20));
        s.add("topup", "username", u, "created_at", s.minutesAgo(60 * 24 * 10), "status", "COMPLETED", "subscription_id", sub, "amount", s.money(20), "method", "Card");
        s.add("topup", "username", u, "created_at", s.minutesAgo(60 * 24 * 25), "status", "COMPLETED", "subscription_id", sub, "amount", s.money(10), "method", "Voucher");
    }
}
