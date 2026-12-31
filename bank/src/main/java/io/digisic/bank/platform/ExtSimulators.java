package io.digisic.bank.platform;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Built-in behaviour of the external services. Deterministic on purpose, so test scripts can rely on it:
 * a payment whose cents are .13 is declined, an amount over 5000 is declined, a name containing FAIL is rejected by the
 * identity check, a username containing "uninsured" is not eligible, and anything else succeeds.
 */
public final class ExtSimulators {
    private ExtSimulators() {}

    public static Map<String, Object> handle(String path, Map<String, Object> req) {
        Map<String, Object> out = new LinkedHashMap<>();
        switch (path) {
            case "/payments/authorize" -> {
                BigDecimal amt = amount(req.get("amount"));
                out.put("id", "pay_" + UUID.randomUUID().toString().substring(0, 8));
                out.put("reference", req.get("reference"));
                out.put("amount", amt);
                if (amt.remainder(BigDecimal.ONE).movePointRight(2).abs().intValue() == 13) {
                    out.put("status", "DECLINED"); out.put("reason", "insufficient funds");
                } else if (amt.compareTo(new BigDecimal("5000")) > 0) {
                    out.put("status", "DECLINED"); out.put("reason", "amount over the card limit");
                } else {
                    out.put("status", "APPROVED"); out.put("authCode", "A" + (100000 + Math.abs(String.valueOf(req.get("reference")).hashCode()) % 900000));
                }
            }
            case "/payments/refund" -> {
                out.put("id", "ref_" + UUID.randomUUID().toString().substring(0, 8));
                out.put("reference", req.get("reference"));
                out.put("amount", amount(req.get("amount")));
                out.put("status", "REFUNDED");
            }
            case "/identity/verify" -> {
                String name = String.valueOf(req.getOrDefault("fullName", "")).toUpperCase();
                out.put("id", "kyc_" + UUID.randomUUID().toString().substring(0, 8));
                if (name.contains("FAIL")) { out.put("status", "REJECTED"); out.put("reason", "document did not match"); out.put("score", 12); }
                else if (name.contains("REVIEW")) { out.put("status", "MANUAL_REVIEW"); out.put("reason", "needs a second look"); out.put("score", 58); }
                else { out.put("status", "VERIFIED"); out.put("score", 91); }
            }
            case "/eligibility/check" -> {
                String user = String.valueOf(req.getOrDefault("customer", "")).toLowerCase();
                out.put("id", "elig_" + UUID.randomUUID().toString().substring(0, 8));
                if (user.contains("uninsured")) { out.put("status", "NOT_ELIGIBLE"); out.put("reason", "no active cover found"); }
                else { out.put("status", "ELIGIBLE"); out.put("plan", "Standard cover"); out.put("copay", new BigDecimal("20.00")); }
            }
            case "/dispatch/assign" -> {
                String[] couriers = { "Maya", "Diego", "Aisha", "Tom", "Yuki", "Pavel" };
                int h = Math.abs(String.valueOf(req.get("reference")).hashCode());
                out.put("id", "dsp_" + UUID.randomUUID().toString().substring(0, 8));
                out.put("status", "ASSIGNED");
                out.put("courier", couriers[h % couriers.length]);
                out.put("etaMinutes", 18 + h % 17);
            }
            default -> { out.put("status", "UNKNOWN_OPERATION"); }
        }
        return out;
    }

    private static BigDecimal amount(Object o) {
        try { return new BigDecimal(String.valueOf(o)).setScale(2, java.math.RoundingMode.HALF_UP); } catch (Exception e) { return BigDecimal.ZERO; }
    }
}
