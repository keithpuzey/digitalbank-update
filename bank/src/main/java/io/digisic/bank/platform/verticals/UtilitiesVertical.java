package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiPower: tariffs, supply accounts, meter readings that generate bills, bill payment and outage reporting. */
@Component
public class UtilitiesVertical implements VerticalModule {

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("utilities", "DigiPower", "Utilities", "fa-bolt", "#1565c0", "#0a2f66")
                .look("side", "power", "dashboard")
                .tagline("Electricity, gas and water accounts")
                .intro("Open a supply account on a tariff, submit meter readings that generate bills, pay them and report outages.")
                .highlight("Tariff comparison", "Meter readings to bills", "Bill payment", "Outage reporting & updates");

        v.entity(EntityDef.catalog("tariff", "util_tariff", "Tariff", "Tariffs", "fa-list-alt")
                .text("name", "Name").req().len(100)
                .select("utility", "Utility", "ELECTRICITY", "GAS", "WATER").req()
                .dec("unit_rate", "Unit rate").req()
                .dec("standing_charge", "Daily standing charge").req()
                .text("unit_label", "Unit").len(10)
                .area("description", "Description").len(300).hide()
                .flag("active", "Available").def("1")
                .grid().title("name").badge("utility")
                .search("name", "description").facets("utility")
                .list("name", "utility", "unit_rate", "standing_charge", "unit_label")
                .cta("Open an account", "fa-plug", "account", "tariff_id").order("utility, unit_rate"));

        v.entity(EntityDef.record("account", "util_account", "Account", "Accounts", "fa-plug").view("cards")
                .statuses("ACTIVE", "CLOSED")
                .ref("tariff_id", "Tariff", "tariff", "name").req().where("active = 1")
                .text("premises", "Supply address").req().len(200).profile("address")
                .text("meter_no", "Meter number").sys()
                .dec("last_reading", "Last reading").sys()
                .money("balance", "Amount owing").sys()
                .title("meter_no").list("meter_no", "tariff_id", "premises", "last_reading", "balance", "status")
                .createLabel("Open an account")
                .action("close", "Close account", "fa-ban", "danger", "CLOSED", "ACTIVE")
                .child("reading", "account_id", "Meter readings").child("bill", "account_id", "Bills")
                .cta("Submit a reading", "fa-tachometer", "reading", "account_id"));

        v.entity(EntityDef.record("reading", "util_reading", "Meter reading", "Meter readings", "fa-tachometer")
                .ref("account_id", "Account", "account", "meter_no").req().where("status = 'ACTIVE'")
                .dec("reading_value", "Reading").req()
                .dec("consumption", "Consumption").sys()
                .date("read_on", "Read on").sys()
                .title("reading_value").list("account_id", "reading_value", "consumption", "read_on").createLabel("Submit a reading"));

        v.entity(EntityDef.record("bill", "util_bill", "Bill", "Bills", "fa-file-text-o").view("cards")
                .statuses("ISSUED", "PAID", "OVERDUE")
                .ref("account_id", "Account", "account", "meter_no").sys()
                .text("period_label", "Period").sys()
                .dec("units", "Units").sys()
                .money("amount", "Amount").sys()
                .date("due_on", "Due").sys()
                .title("period_label").list("period_label", "account_id", "units", "amount", "due_on", "status").systemOnly()
                .revenue("amount")
                .action("pay", "Pay bill", "fa-credit-card", "primary", "PAID", "ISSUED", "OVERDUE")
                .adminAction("overdue", "Mark overdue", "fa-exclamation-circle", "warning", "OVERDUE", "ISSUED"));

        v.entity(EntityDef.record("outage", "util_outage", "Outage report", "Outages", "fa-warning").view("board")
                .statuses("REPORTED", "INVESTIGATING", "RESOLVED")
                .text("area", "Area / postcode").req().len(100)
                .select("utility", "Utility", "ELECTRICITY", "GAS", "WATER").req()
                .area("description", "What are you seeing?").len(400)
                .list("id", "area", "utility", "description", "status", "created_at").createLabel("Report an outage")
                .adminAction("investigate", "Investigate", "fa-search", "info", "INVESTIGATING", "REPORTED")
                .adminAction("resolve", "Mark resolved", "fa-check", "success", "RESOLVED", "REPORTED", "INVESTIGATING"));

        v.kpi("Tariffs", "fa-list-alt", "SELECT COUNT(*) FROM util_tariff WHERE active = 1")
         .kpi("Active accounts", "fa-plug", "SELECT COUNT(*) FROM util_account WHERE status = 'ACTIVE'")
         .kpiMoney("Billed", "fa-money", "SELECT COALESCE(SUM(amount),0) FROM util_bill")
         .kpi("Open outages", "fa-warning", "SELECT COUNT(*) FROM util_outage WHERE status <> 'RESOLVED'")
         .myKpiMoney("I owe", "fa-credit-card", "SELECT COALESCE(SUM(amount),0) FROM util_bill WHERE username = ? AND status <> 'PAID'");
        return v;
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        if ("account".equals(e.key)) {
            v.put("meter_no", HookUtil.ref("MTR", 9));
            v.put("last_reading", new BigDecimal("0.00"));
            v.put("balance", new BigDecimal("0.00"));
        } else if ("reading".equals(e.key)) {
            Map<String, Object> acct = HookUtil.row(c, "account", HookUtil.l(v.get("account_id")));
            BigDecimal last = HookUtil.bd(acct.get("last_reading")), now = HookUtil.bd(v.get("reading_value"));
            if (now.compareTo(last) < 0) throw new PlatformException("The reading must be at least the previous reading (" + last.toPlainString() + ").");
            v.put("consumption", HookUtil.round(now.subtract(last)));
            v.put("read_on", java.sql.Date.valueOf(LocalDate.now()));
        }
    }

    @Override
    public void afterCreate(Ctx c, EntityDef e, long id, Map<String, Object> v) {
        if (!"reading".equals(e.key)) return;
        long acctId = HookUtil.l(v.get("account_id"));
        Map<String, Object> acct = HookUtil.row(c, "account", acctId);
        Map<String, Object> tariff = HookUtil.row(c, "tariff", HookUtil.l(acct.get("tariff_id")));
        BigDecimal units = HookUtil.bd(v.get("consumption"));
        BigDecimal amount = HookUtil.round(units.multiply(HookUtil.bd(tariff.get("unit_rate"))).add(HookUtil.bd(tariff.get("standing_charge")).multiply(BigDecimal.valueOf(30))));
        Map<String, Object> bill = new LinkedHashMap<>();
        bill.put("username", acct.get("username"));
        bill.put("status", "ISSUED");
        bill.put("account_id", acctId);
        bill.put("period_label", LocalDate.now().getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + LocalDate.now().getYear());
        bill.put("units", units);
        bill.put("amount", amount);
        bill.put("due_on", java.sql.Date.valueOf(LocalDate.now().plusDays(14)));
        c.store.insert(c.vertical.entity("bill"), bill);
        c.jdbc.update("UPDATE util_account SET last_reading = ?, balance = balance + ? WHERE id = ?", v.get("reading_value"), amount, acctId);
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("bill".equals(e.key) && "pay".equals(a.key))
            c.jdbc.update("UPDATE util_account SET balance = balance - ? WHERE id = ? AND balance >= ?", rec.get("amount"), rec.get("account_id"), rec.get("amount"));
    }

    @Override
    public void seed(Seeder s) {
        Object[][] t = {
            { "Standard Variable Electricity", "ELECTRICITY", 0.2800, 0.5300, "kWh", "Flexible, no exit fees." },
            { "Fixed Saver 12 Electricity", "ELECTRICITY", 0.2450, 0.5300, "kWh", "Price fixed for 12 months." },
            { "Green Electricity 100% Renewable", "ELECTRICITY", 0.2750, 0.5300, "kWh", "Matched with renewable generation." },
            { "Standard Gas", "GAS", 0.0720, 0.3000, "kWh", "Flexible, no exit fees." },
            { "Fixed Gas 24", "GAS", 0.0650, 0.3000, "kWh", "Price fixed for 24 months." },
            { "Metered Water", "WATER", 0.0031, 0.4000, "litre", "Pay for what you use." },
        };
        for (Object[] r : t)
            s.add("tariff", "name", r[0], "utility", r[1], "unit_rate", BigDecimal.valueOf((Double) r[2]).setScale(4), "standing_charge", BigDecimal.valueOf((Double) r[3]).setScale(4),
                    "unit_label", r[4], "description", r[5], "active", 1);
    }

    @Override
    public void seedUser(Seeder s, String u) {
        List<Map<String, Object>> tariffs = s.store.jdbc().queryForList("SELECT id, unit_rate, standing_charge FROM util_tariff WHERE active = 1");
        if (tariffs.isEmpty()) return;
        Map<String, Object> t = tariffs.get(0);
        BigDecimal reading = new BigDecimal("12000.00");
        long acct = s.add("account", "username", u, "created_at", s.minutesAgo(60 * 24 * 120), "status", "ACTIVE", "tariff_id", t.get("id"),
                "premises", "12 Demo Street, Sampletown", "meter_no", s.code("MTR", 9), "last_reading", reading, "balance", BigDecimal.ZERO.setScale(2));
        BigDecimal owing = BigDecimal.ZERO;
        String[] st = { "PAID", "PAID", "ISSUED" };
        for (int i = 0; i < 3; i++) {
            BigDecimal units = s.money(180 + s.rnd.nextInt(220));
            BigDecimal amount = HookUtil.round(units.multiply(HookUtil.bd(t.get("unit_rate"))).add(HookUtil.bd(t.get("standing_charge")).multiply(BigDecimal.valueOf(30))));
            LocalDate month = LocalDate.now().minusMonths(3 - i);
            reading = reading.add(units);
            s.add("reading", "username", u, "created_at", s.minutesAgo(60 * 24 * 30 * (3 - i)), "account_id", acct, "reading_value", reading, "consumption", units, "read_on", Date(month));
            s.add("bill", "username", u, "created_at", s.minutesAgo(60 * 24 * 30 * (3 - i)), "status", st[i], "account_id", acct,
                    "period_label", month.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + month.getYear(), "units", units, "amount", amount,
                    "due_on", Date(month.plusDays(14)));
            if (!"PAID".equals(st[i])) owing = owing.add(amount);
        }
        s.store.jdbc().update("UPDATE util_account SET last_reading = ?, balance = ? WHERE id = ?", reading, owing, acct);
        s.add("outage", "username", u, "created_at", s.minutesAgo(60 * 24 * 9), "status", "RESOLVED", "area", "Sampletown SA1", "utility", "ELECTRICITY", "description", "Power cut across the street.");
    }

    private static java.sql.Date Date(LocalDate d) { return java.sql.Date.valueOf(d); }
}
