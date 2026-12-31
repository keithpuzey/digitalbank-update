package io.digisic.bank.platform;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.digisic.bank.service.BillPayService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** The signed-in user's own demo controls, for scripts: set a demo up for one login and tear it down again. */
@RestController
@RequestMapping("/api/v1/my-demo")
@Tag(name = "My demo", description = "Demo controls that apply only to the signed-in user, for a limited time")
public class MyDemoApiController {

    private final UserDemoControls mine;
    private final ExternalServices external;
    private final VerticalRegistry registry;
    @Autowired private BillPayService billPay;
    @Autowired private DemoFlags flags;
    @Autowired private UsageService usage;

    public MyDemoApiController(UserDemoControls mine, ExternalServices external, VerticalRegistry registry) {
        this.mine = mine; this.external = external; this.registry = registry;
    }

    @Operation(summary = "Your current demo settings")
    @GetMapping
    public Map<String, Object> get(Authentication a) {
        String u = a.getName();
        Map<String, Object> out = new LinkedHashMap<>();
        List<Map<String, Object>> demos = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        keys.add(UserDemoControls.ALL);
        for (VerticalDef v : registry.all()) if (!v.builtIn && !"policy".equals(v.key)) keys.add(v.key);
        for (String k : keys) {
            UserDemoControls.Entry e = mine.row(u, k);
            if (e.latencyMs == 0 && e.errorPct == 0 && !e.drift && e.defects.isEmpty()) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("demo", UserDemoControls.ALL.equals(k) ? "all" : k); m.put("latencyMs", e.latencyMs); m.put("errorPct", e.errorPct);
            m.put("drift", e.drift); m.put("defects", e.defects); m.put("expiresAt", e.expiresAt == null ? null : e.expiresAt.toString());
            demos.add(m);
        }
        List<Map<String, Object>> svcs = new ArrayList<>();
        for (ExternalServices.Def d : external.defs()) {
            UserDemoControls.Ext e = mine.ext(u, d.key());
            if (e == null) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("service", d.key()); m.put("mode", e.mode); m.put("baseUrl", e.baseUrl); m.put("timeoutMs", e.timeoutMs);
            m.put("latencyMs", e.latencyMs); m.put("errorPct", e.errorPct); m.put("expiresAt", e.expiresAt == null ? null : e.expiresAt.toString());
            svcs.add(m);
        }
        out.put("user", u); out.put("demos", demos); out.put("services", svcs);
        return out;
    }

    @Operation(summary = "Set your own controls for one demo (or 'all'): latencyMs, errorPct, drift, defects (misaligned, truncated, overlap, colour), minutes (5-480)")
    @PutMapping("/demos/{key}")
    public Map<String, Object> demo(@PathVariable String key, @RequestBody Map<String, Object> body, Authentication a) {
        LinkedHashSet<String> defects = new LinkedHashSet<>();
        if (body.get("defects") instanceof List<?> l) for (Object o : l) defects.add(String.valueOf(o));
        mine.save(a.getName(), "all".equals(key) ? UserDemoControls.ALL : key, num(body.get("latencyMs")), num(body.get("errorPct")),
                Boolean.parseBoolean(String.valueOf(body.get("drift"))), defects, body.containsKey("minutes") ? num(body.get("minutes")) : 60);
        return get(a);
    }

    @Operation(summary = "Point one external service at your own address (mode EXTERNAL with an https baseUrl) or back to the built-in one (mode BUILTIN)")
    @PutMapping("/services/{key}")
    public Map<String, Object> service(@PathVariable String key, @RequestBody Map<String, Object> body, Authentication a) {
        mine.saveExt(a.getName(), key, String.valueOf(body.getOrDefault("mode", "BUILTIN")), String.valueOf(body.getOrDefault("baseUrl", "")),
                body.containsKey("timeoutMs") ? num(body.get("timeoutMs")) : 3000, num(body.get("latencyMs")), num(body.get("errorPct")),
                body.containsKey("minutes") ? num(body.get("minutes")) : 60);
        return get(a);
    }

    @Operation(summary = "Clear all of your own demo settings")
    @DeleteMapping
    public Map<String, Object> clear(Authentication a) {
        mine.clear(a.getName());
        flags.clear(a.getName());
        return get(a);
    }

    @Operation(summary = "Scenario flags: every flag that exists for each demo and whether it is on for you")
    @GetMapping("/flags")
    public List<Map<String, Object>> getFlags(Authentication a) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (DemoFlags.Def d : DemoFlags.DEFS) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("demo", d.vertical()); m.put("flag", d.key()); m.put("label", d.label()); m.put("description", d.description());
            java.sql.Timestamp t = flags.expiry(a.getName(), d.vertical(), d.key());
            m.put("on", t != null); m.put("expiresAt", t == null ? null : t.toLocalDateTime().toString());
            out.add(m);
        }
        return out;
    }

    @Operation(summary = "Switch scenario flags on for one demo. The list replaces what was on; an empty list switches them all off. Body: {\"flags\":[\"payment-declined\"],\"minutes\":60}")
    @PutMapping("/flags/{demo}")
    public List<Map<String, Object>> putFlags(@PathVariable String demo, @RequestBody Map<String, Object> body, Authentication a) {
        Object f = body.get("flags");
        java.util.Set<String> keys = new LinkedHashSet<>();
        if (f instanceof List<?> l) for (Object o : l) keys.add(String.valueOf(o));
        int minutes = body.get("minutes") instanceof Number n ? n.intValue() : 60;
        flags.set(a.getName(), demo, keys, minutes);
        usage.event("platform", "my-demo", "USER_FLAG", "API scenario flags for " + demo + ": " + (keys.isEmpty() ? "none" : String.join("+", keys)) + ", " + minutes + " min", a.getName(), null);
        return getFlags(a);
    }

    @Operation(summary = "Switch all your scenario flags off")
    @DeleteMapping("/flags")
    public List<Map<String, Object>> clearFlags(Authentication a) {
        flags.clear(a.getName());
        return getFlags(a);
    }

    @Operation(summary = "Calls the demos made to the outside services on your behalf")
    @GetMapping("/calls")
    public List<Map<String, Object>> calls(Authentication a) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ExternalServices.Call c : external.recentFor(a.getName(), 100)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("time", c.time.toString()); m.put("service", c.service); m.put("demo", c.vertical); m.put("mode", c.mode);
            m.put("target", c.target); m.put("status", c.status); m.put("ms", c.ms); m.put("outcome", c.outcome);
            out.add(m);
        }
        return out;
    }

    @Operation(summary = "Bill Pay: make your active schedules due today (action 'due') or run what is due now (action 'run')")
    @PostMapping("/recurring/{action}")
    public Map<String, Object> recurring(@PathVariable String action, Authentication a) {
        Map<String, Object> out = new LinkedHashMap<>();
        if ("due".equals(action)) out.put("madeDue", billPay.makeDueNow(a.getName()));
        else if ("run".equals(action)) out.put("processed", billPay.runDueForUser(a.getName(), LocalDate.now()));
        else throw new PlatformException("Unknown action.");
        return out;
    }

    @org.springframework.web.bind.annotation.ExceptionHandler(PlatformException.class)
    public org.springframework.http.ResponseEntity<Map<String, Object>> rejected(PlatformException e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", e.getStatus()); m.put("message", e.getMessage());
        return org.springframework.http.ResponseEntity.status(e.getStatus()).body(m);
    }

    private static int num(Object o) {
        try { return (int) Double.parseDouble(String.valueOf(o)); } catch (Exception e) { return 0; }
    }
}
