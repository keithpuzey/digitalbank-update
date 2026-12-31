package io.digisic.bank.platform;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/** All verticals known to the application, in menu order. "financial" is the existing Digital Bank. */
@Component
public class VerticalRegistry {

    public static final String FINANCIAL = "financial";
    /** Pseudo vertical used for the admin console itself; never counted in usage reports. */
    public static final String PLATFORM = "platform";

    private static final List<String> ORDER = List.of(FINANCIAL, "retail", "travel", "grocery", "health",
            "insurance", "telecom", "logistics", "gov", "utilities", "manufacturing", "streaming", "realestate", "crm", "events", "delivery", "wallet", "policy");

    private final Map<String, VerticalModule> modules = new LinkedHashMap<>();
    private final Map<String, VerticalDef> defs = new LinkedHashMap<>();

    public VerticalRegistry(List<VerticalModule> found) {
        VerticalDef fin = new VerticalDef(FINANCIAL, "DigiBank", "Financial services", "fa-university", "#0f5fd7", "#0a2f6b")
                .tagline("Digital banking, payments, loans and cards")
                .intro("The original Digital Bank: accounts, transfers, bill pay, cards, loans, disputes and budgeting.")
                .highlight("Accounts & transfers", "Cards & loans", "Bill pay & P2P", "Open Banking");
        fin.builtIn = true;
        fin.homeUrl = "/home";
        defs.put(FINANCIAL, fin);

        Map<String, VerticalModule> byKey = new LinkedHashMap<>();
        for (VerticalModule m : found) byKey.put(m.definition().key, m);
        for (String k : ORDER) {
            VerticalModule m = byKey.remove(k);
            if (m != null) register(m);
        }
        for (VerticalModule m : byKey.values()) register(m);
    }

    private void register(VerticalModule m) {
        modules.put(m.definition().key, m);
        defs.put(m.definition().key, m.definition());
    }

    public VerticalDef get(String key) { return defs.get(key); }
    public VerticalModule module(String key) { return modules.get(key); }
    public boolean exists(String key) { return defs.containsKey(key); }
    public List<VerticalDef> all() { return new ArrayList<>(defs.values()); }
    public List<VerticalModule> modules() { return new ArrayList<>(modules.values()); }
    public List<String> keys() { return new ArrayList<>(defs.keySet()); }
}
