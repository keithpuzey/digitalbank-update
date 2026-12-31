package io.digisic.bank.platform.verticals;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.digisic.bank.platform.*;

/** DigiWallet: open a wallet after an identity check, top it up and pay people. The identity and payment checks come from the external services. */
@Component
public class WalletVertical implements VerticalModule {

    @Autowired private ExternalServices ext;
    @Autowired private DemoFlags flags;

    private final VerticalDef def = build();

    @Override
    public VerticalDef definition() { return def; }

    private static VerticalDef build() {
        VerticalDef v = new VerticalDef("wallet", "DigiWallet", "Digital wallet and payments", "fa-credit-card", "#0ca678", "#064e3b")
                .look("side", "wallet", "dashboard")
                .tagline("Open a wallet in minutes, then top up and pay")
                .intro("Apply for a wallet, pass an identity check, then top up and pay people. A name containing FAIL is rejected and one containing REVIEW goes to manual review, so onboarding has more than one outcome to test.")
                .highlight("Onboarding with identity verification", "Manual review and approval", "Top-ups and payments through an external service", "Balance protected against overdraft");

        v.entity(EntityDef.record("application", "wallet_application", "Application", "Applications", "fa-id-card-o").view("cards")
                .statuses("VERIFIED", "MANUAL_REVIEW", "APPROVED", "REJECTED")
                .text("full_name", "Full name").req().len(120).profile("fullName")
                .date("date_of_birth", "Date of birth").req().profile("dob")
                .text("email", "Email").req().len(120).profile("email")
                .text("document_ref", "ID document number").req().len(40)
                .text("kyc_ref", "Check reference").sys().len(40)
                .intf("kyc_score", "Check score").sys()
                .text("kyc_note", "Check result").sys().len(120)
                .list("id", "created_at", "full_name", "kyc_score", "status")
                .createLabel("Open a wallet").viewAll()
                .adminAction("approve", "Approve", "fa-check", "success", "APPROVED", "MANUAL_REVIEW")
                .adminAction("reject", "Reject", "fa-times", "danger", "REJECTED", "MANUAL_REVIEW"));

        v.entity(EntityDef.record("account", "wallet_account", "Wallet", "Wallets", "fa-credit-card").view("cards")
                .statuses("ACTIVE", "FROZEN")
                .text("label", "Name").sys().len(80)
                .text("account_no", "Wallet number").sys().len(20)
                .money("balance", "Balance").sys()
                .text("currency", "Currency").sys().len(3)
                .list("label", "account_no", "balance", "currency", "status")
                .systemOnly().viewAll()
                .adminAction("freeze", "Freeze", "fa-lock", "warning", "FROZEN", "ACTIVE")
                .adminAction("unfreeze", "Unfreeze", "fa-unlock", "success", "ACTIVE", "FROZEN"));

        v.entity(EntityDef.record("topup", "wallet_topup", "Top-up", "Top-ups", "fa-plus-circle").view("cards")
                .statuses("COMPLETED")
                .ref("account_id", "Wallet", "account", "label").req().where("status = 'ACTIVE'")
                .money("amount", "Amount").req().range(1, 5000)
                .select("source", "Pay from", "Card", "Bank transfer").req()
                .text("auth_code", "Payment authorisation").sys().len(30)
                .list("id", "created_at", "account_id", "amount", "source", "status")
                .createLabel("Top up"));

        v.entity(EntityDef.record("payment", "wallet_payment", "Payment", "Payments", "fa-send").view("cards")
                .statuses("COMPLETED", "REVERSED")
                .ref("account_id", "Pay from", "account", "label").req().where("status = 'ACTIVE'")
                .text("payee", "Pay to").req().len(100)
                .money("amount", "Amount").req().range(0, 5000)
                .text("note", "Note").len(140)
                .text("auth_code", "Payment authorisation").sys().len(30)
                .list("id", "created_at", "payee", "amount", "status")
                .revenue("amount").createLabel("Pay someone")
                .action("reverse", "Reverse", "fa-undo", "warning", "REVERSED", "COMPLETED"));

        v.kpi("Wallets", "fa-credit-card", "SELECT COUNT(*) FROM wallet_account")
         .kpi("Waiting for review", "fa-eye", "SELECT COUNT(*) FROM wallet_application WHERE status = 'MANUAL_REVIEW'")
         .kpiMoney("Money held", "fa-money", "SELECT COALESCE(SUM(balance),0) FROM wallet_account")
         .kpiMoney("Paid out", "fa-send", "SELECT COALESCE(SUM(amount),0) FROM wallet_payment WHERE status = 'COMPLETED'")
         .myKpiMoney("My balance", "fa-credit-card", "SELECT COALESCE(SUM(balance),0) FROM wallet_account WHERE username = ?");
        return v;
    }

    private static void ownAccount(Ctx c, Map<String, Object> v) {
        Map<String, Object> acct = HookUtil.row(c, "account", HookUtil.l(v.get("account_id")));
        if (acct == null || (!c.admin && !c.username.equals(String.valueOf(acct.get("username"))))) throw new PlatformException("Please choose one of your own wallets.");
        if (!"ACTIVE".equals(String.valueOf(acct.get("status")))) throw new PlatformException("That wallet is frozen.");
    }

    @Override
    public void beforeCreate(Ctx c, EntityDef e, Map<String, Object> v) {
        switch (e.key) {
            case "application" -> {
                Map<String, Object> r = ext.verifyIdentity("wallet", String.valueOf(v.get("full_name")), c.username);
                String st = String.valueOf(r.get("status"));
                v.put("kyc_ref", String.valueOf(r.get("id")));
                v.put("kyc_score", HookUtil.i(r.getOrDefault("score", 0)));
                v.put("kyc_note", r.get("reason") == null ? "Identity confirmed" : String.valueOf(r.get("reason")));
                v.put("status", "VERIFIED".equals(st) ? "VERIFIED" : "MANUAL_REVIEW".equals(st) ? "MANUAL_REVIEW" : "REJECTED");
            }
            case "topup" -> {
                flags.failIf(c.username, "wallet", "topup-fails", "The top-up could not be completed. Please try again.");
                ownAccount(c, v);
                BigDecimal amt = HookUtil.bd(v.get("amount"));
                v.put("auth_code", ext.authorizePayment("wallet", "TOP-" + c.username + "-" + System.currentTimeMillis(), amt, c.username));
                v.put("status", "COMPLETED");
                c.jdbc.update("UPDATE wallet_account SET balance = balance + ? WHERE id = ?", amt, v.get("account_id"));
            }
            case "payment" -> {
                ownAccount(c, v);
                BigDecimal amt = HookUtil.bd(v.get("amount"));
                if (amt.signum() <= 0) throw new PlatformException("Enter an amount above zero.");
                int ok = c.jdbc.update("UPDATE wallet_account SET balance = balance - ? WHERE id = ? AND balance >= ?", amt, v.get("account_id"), amt);
                if (ok != 1) throw new PlatformException("Insufficient funds in that wallet.");
                v.put("auth_code", ext.authorizePayment("wallet", "PAY-" + c.username + "-" + System.currentTimeMillis(), amt, c.username));
                v.put("status", "COMPLETED");
            }
            default -> { }
        }
    }

    @Override
    public void afterCreate(Ctx c, EntityDef e, long id, Map<String, Object> v) {
        if ("application".equals(e.key) && "VERIFIED".equals(v.get("status"))) openWallet(c.jdbc, c.username, String.valueOf(v.get("full_name")));
    }

    private static void openWallet(org.springframework.jdbc.core.JdbcTemplate jdbc, String user, String name) {
        Integer have = jdbc.queryForObject("SELECT COUNT(*) FROM wallet_account WHERE username = ?", Integer.class, user);
        if (have != null && have > 0) return;
        jdbc.update("INSERT INTO wallet_account (username, created_at, status, label, account_no, balance, currency) VALUES (?, CURRENT_TIMESTAMP, 'ACTIVE', ?, ?, 0, 'USD')",
                user, "Wallet of " + name, "W" + (10000000 + Math.abs((user + System.nanoTime()).hashCode()) % 89999999));
    }

    @Override
    public void afterAction(Ctx c, EntityDef e, Map<String, Object> rec, EntityDef.Action a) {
        if ("application".equals(e.key) && "approve".equals(a.key)) openWallet(c.jdbc, String.valueOf(rec.get("username")), String.valueOf(rec.get("full_name")));
        if ("payment".equals(e.key) && "reverse".equals(a.key)) {
            c.jdbc.update("UPDATE wallet_account SET balance = balance + ? WHERE id = ?", rec.get("amount"), rec.get("account_id"));
            ext.refundPayment("wallet", "PAY-" + rec.get("id"), HookUtil.bd(rec.get("amount")), String.valueOf(rec.get("username")));
        }
    }

    @Override
    public void seedUser(Seeder s, String u) {
        s.add("application", "username", u, "created_at", s.minutesAgo(60 * 24 * 20), "status", "APPROVED", "full_name", u, "date_of_birth", s.day(-365 * 32), "email", u + "@example.com",
                "document_ref", "P" + s.between(1000000, 9999999), "kyc_ref", "kyc_seed", "kyc_score", 91, "kyc_note", "Identity confirmed");
        long acct = s.add("account", "username", u, "created_at", s.minutesAgo(60 * 24 * 20), "status", "ACTIVE", "label", "Everyday wallet", "account_no", "W" + s.between(10000000, 99999999),
                "balance", s.money(850.00), "currency", "USD");
        String[] payees = { "City Power", "Corner Cafe", "Sam (rent share)", "Metro Transit" };
        for (int i = 0; i < payees.length; i++)
            s.add("payment", "username", u, "created_at", s.minutesAgo((i + 1) * 60 * 24 * 2), "status", "COMPLETED", "account_id", acct, "payee", payees[i], "amount", s.money(s.between(5, 90) + 0.0),
                    "note", "Demo payment", "auth_code", "A" + s.between(100000, 999999));
        s.add("topup", "username", u, "created_at", s.minutesAgo(60 * 24 * 5), "status", "COMPLETED", "account_id", acct, "amount", s.money(500.00), "source", "Card", "auth_code", "A" + s.between(100000, 999999));
    }
}
