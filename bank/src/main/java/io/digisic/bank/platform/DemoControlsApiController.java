package io.digisic.bank.platform;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Drives the demo controls from a test script (an administrator's bearer token is needed). */
@RestController
@RequestMapping("/api/v1/demo-controls")
@Tag(name = "Demo controls", description = "Switch latency, errors, capacity limits, UI drift, visual defects and external services on and off")
public class DemoControlsApiController {

    private final DemoControls controls;
    private final VerticalSettings settings;
    private final ExternalServices external;
    private final VerticalRegistry registry;
    private final UsageService usage;
    @org.springframework.beans.factory.annotation.Autowired private io.digisic.bank.service.BillPayScheduler billPayScheduler;

    public DemoControlsApiController(DemoControls controls, VerticalSettings settings, ExternalServices external, VerticalRegistry registry, UsageService usage) {
        this.controls = controls; this.settings = settings; this.external = external; this.registry = registry; this.usage = usage;
    }

    @Operation(summary = "Run every Bill Pay payment that is due now (the same job the scheduler runs every hour)")
    @PostMapping("/recurring/run")
    public Map<String, Object> runRecurring(Authentication a) {
        admin(a);
        int n = billPayScheduler.runDuePayments();
        usage.event("platform", "recurring-payments", "SCHEDULER_RUN", "Run now by " + a.getName() + " (API): " + n + " payment(s)", a.getName(), null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("processed", n);
        return out;
    }

    private static void admin(Authentication a) {
        if (!PlatformSecurity.isAdmin(a)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator only.");
    }

    @Operation(summary = "Current settings of every demo and external service")
    @GetMapping
    public Map<String, Object> all(Authentication a) {
        admin(a);
        Map<String, Object> out = new LinkedHashMap<>();
        List<Map<String, Object>> demos = new ArrayList<>();
        for (VerticalDef v : registry.all()) {
            if (v.builtIn || "policy".equals(v.key)) continue;
            VerticalSettings.Setting s = settings.get(v.key);
            DemoControls.Control c = controls.get(v.key);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", v.key); m.put("name", v.name);
            m.put("enabled", s == null || s.enabled); m.put("latencyMs", s == null ? 0 : s.latencyMs); m.put("errorPct", s == null ? 0 : s.errorPct);
            m.put("capacity", c.capacity); m.put("drift", c.drift); m.put("defects", c.defects);
            demos.add(m);
        }
        out.put("demos", demos);
        List<Map<String, Object>> svcs = new ArrayList<>();
        for (ExternalServices.Def d : external.defs()) {
            ExternalServices.Config c = external.config(d.key());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", d.key()); m.put("label", d.label()); m.put("mode", c.mode); m.put("baseUrl", c.baseUrl);
            m.put("timeoutMs", c.timeoutMs); m.put("latencyMs", c.latencyMs); m.put("errorPct", c.errorPct);
            svcs.add(m);
        }
        out.put("services", svcs);
        out.put("defects", DemoControls.DEFECTS);
        List<String> presets = new ArrayList<>();
        for (String[] p : DemoControls.PRESETS) presets.add(p[0]);
        out.put("presets", presets);
        return out;
    }

    @Operation(summary = "Change one demo: enabled, latencyMs, errorPct, capacity, drift, defects[] (any of misaligned, truncated, overlap, colour). Omitted fields keep their value.")
    @PutMapping("/demos/{key}")
    public Map<String, Object> demo(@PathVariable String key, @RequestBody Map<String, Object> body, Authentication a) {
        admin(a);
        if (!registry.exists(key)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown demo.");
        VerticalSettings.Setting s = settings.get(key);
        DemoControls.Control c = controls.get(key);
        boolean enabled = body.containsKey("enabled") ? Boolean.parseBoolean(String.valueOf(body.get("enabled"))) : (s == null || s.enabled);
        int lat = body.containsKey("latencyMs") ? num(body.get("latencyMs")) : (s == null ? 0 : s.latencyMs);
        int err = body.containsKey("errorPct") ? num(body.get("errorPct")) : (s == null ? 0 : s.errorPct);
        int cap = body.containsKey("capacity") ? num(body.get("capacity")) : c.capacity;
        boolean drift = body.containsKey("drift") ? Boolean.parseBoolean(String.valueOf(body.get("drift"))) : c.drift;
        LinkedHashSet<String> defects = new LinkedHashSet<>(c.defects);
        if (body.get("defects") instanceof List<?> l) { defects.clear(); for (Object o : l) defects.add(String.valueOf(o)); }
        settings.update(key, enabled, lat, err, a.getName());
        controls.save(key, cap, drift, defects, a.getName());
        usage.event("platform", "demo-controls", "CONTROL_CHANGE", key + " (API): " + lat + " ms, " + err + "% errors, capacity " + cap + ", drift=" + drift + ", defects=" + String.join("+", defects), a.getName(), null);
        return all(a);
    }

    @Operation(summary = "Change an external service: mode (BUILTIN or EXTERNAL), baseUrl, timeoutMs, latencyMs, errorPct")
    @PutMapping("/services/{key}")
    public Map<String, Object> service(@PathVariable String key, @RequestBody Map<String, Object> body, Authentication a) {
        admin(a);
        ExternalServices.Config c = external.config(key);
        external.save(key, body.containsKey("mode") ? String.valueOf(body.get("mode")) : c.mode,
                body.containsKey("baseUrl") ? String.valueOf(body.get("baseUrl")) : c.baseUrl,
                body.containsKey("timeoutMs") ? num(body.get("timeoutMs")) : c.timeoutMs,
                body.containsKey("latencyMs") ? num(body.get("latencyMs")) : c.latencyMs,
                body.containsKey("errorPct") ? num(body.get("errorPct")) : c.errorPct, a.getName());
        usage.event("platform", "demo-controls", "SERVICE_CHANGE", key + " (API): " + external.config(key).mode + " " + external.config(key).baseUrl, a.getName(), null);
        return all(a);
    }

    @Operation(summary = "Apply a preset: clean, surge, slow-backend, slow-payments, payments-down, ui-drift, visual-defects")
    @PostMapping("/presets/{name}")
    public Map<String, Object> preset(@PathVariable String name, Authentication a) {
        admin(a);
        controls.applyPreset(name, a.getName());
        usage.event("platform", "demo-controls", "PRESET", "Preset " + name + " (API)", a.getName(), null);
        return all(a);
    }

    @Operation(summary = "The most recent calls the demos made to the external services")
    @GetMapping("/calls")
    public List<Map<String, Object>> calls(Authentication a) {
        admin(a);
        List<Map<String, Object>> out = new ArrayList<>();
        for (ExternalServices.Call c : external.recent(100)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("time", c.time.toString()); m.put("service", c.service); m.put("demo", c.vertical); m.put("mode", c.mode);
            m.put("target", c.target); m.put("status", c.status); m.put("ms", c.ms); m.put("outcome", c.outcome);
            out.add(m);
        }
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
