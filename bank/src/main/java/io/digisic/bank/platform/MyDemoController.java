package io.digisic.bank.platform;

import java.security.Principal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.digisic.bank.feature.FeatureFlagService;
import io.digisic.bank.service.BillPayService;

/**
 * "My demo": any signed-in user (not only administrators) sets up a demo for their own login. Everything here applies to
 * this user's own requests only and ends after the time they choose.
 */
@Controller
public class MyDemoController {

    private final UserDemoControls mine;
    private final ExternalServices external;
    private final VerticalRegistry registry;
    private final UsageService usage;
    @Autowired private DemoFlags flags;
    @Autowired private BillPayService billPay;
    @Autowired private FeatureFlagService featureFlags;

    public MyDemoController(UserDemoControls mine, ExternalServices external, VerticalRegistry registry, UsageService usage) {
        this.mine = mine; this.external = external; this.registry = registry; this.usage = usage;
    }

    @GetMapping("/my-demo")
    public String page(Model model, Principal p, jakarta.servlet.http.HttpServletRequest req) {
        String u = p.getName();
        List<Map<String, Object>> rows = new ArrayList<>();
        Map<String, Object> all = new LinkedHashMap<>();
        all.put("key", "all"); all.put("name", "All my demos"); all.put("color", "#14377a"); all.put("c", mine.row(u, UserDemoControls.ALL));
        rows.add(all);
        for (VerticalDef v : registry.all()) {
            if (v.builtIn || "policy".equals(v.key)) continue;
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("key", v.key); r.put("name", v.name); r.put("color", v.color); r.put("c", mine.row(u, v.key));
            rows.add(r);
        }
        List<Map<String, Object>> svcs = new ArrayList<>();
        for (ExternalServices.Def d : external.defs()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("d", d);
            UserDemoControls.Ext e = mine.ext(u, d.key());
            m.put("c", e == null ? new UserDemoControls.Ext() : e);
            m.put("custom", e != null);
            svcs.add(m);
        }
        List<Map<String, Object>> fl = new ArrayList<>();
        for (Map.Entry<String, String> v : DemoFlags.VERTICALS.entrySet()) {
            Map<String, Object> g = new LinkedHashMap<>();
            g.put("key", v.getKey()); g.put("name", v.getValue());
            List<Map<String, Object>> items = new ArrayList<>();
            for (DemoFlags.Def d : DemoFlags.DEFS) if (d.vertical().equals(v.getKey())) {
                Map<String, Object> i = new LinkedHashMap<>();
                i.put("key", d.key()); i.put("label", d.label()); i.put("description", d.description()); i.put("on", flags.isOn(u, d.vertical(), d.key()));
                items.add(i);
            }
            g.put("flags", items);
            fl.add(g);
        }
        model.addAttribute("flagGroups", fl);
        model.addAttribute("rows", rows);
        model.addAttribute("services", svcs);
        model.addAttribute("defects", DemoControls.DEFECTS);
        model.addAttribute("calls", external.recentFor(u, 15));
        model.addAttribute("user", u);
        model.addAttribute("until", mine.summary(u).get("until"));
        model.addAttribute("recurringOn", featureFlags.isEnabled(u, "recurring-payments"));
        model.addAttribute("extBase", req.getScheme() + "://" + req.getServerName() + ("https".equals(req.getScheme()) && req.getServerPort() == 443 || "http".equals(req.getScheme()) && req.getServerPort() == 80 ? "" : ":" + req.getServerPort()) + req.getContextPath() + "/ext");
        return "demo/my-demo";
    }

    @PostMapping("/my-demo/demo/{key}")
    public String saveDemo(@PathVariable String key, Principal p, RedirectAttributes ra, @RequestParam(defaultValue = "0") int latencyMs,
            @RequestParam(defaultValue = "0") int errorPct, @RequestParam(defaultValue = "false") boolean drift,
            @RequestParam(required = false) List<String> defect, @RequestParam(defaultValue = "60") int minutes) {
        try {
            String k = "all".equals(key) ? UserDemoControls.ALL : key;
            mine.save(p.getName(), k, latencyMs, errorPct, drift, defect == null ? Set.of() : new LinkedHashSet<>(defect), minutes);
            usage.event("platform", "my-demo", "USER_CONTROL", "Own demo settings for " + key + ": " + latencyMs + " ms, " + errorPct + "% errors, drift=" + drift
                    + ", defects=" + (defect == null ? "none" : String.join("+", defect)) + ", " + minutes + " min", p.getName(), null);
            ra.addFlashAttribute("msg", "Saved for " + ("all".equals(key) ? "all your demos" : registry.get(key).name) + ".");
        } catch (PlatformException e) { ra.addFlashAttribute("err", e.getMessage()); }
        return "redirect:/my-demo";
    }

    @PostMapping("/my-demo/flags/{key}")
    public String saveFlags(@PathVariable String key, Principal p, RedirectAttributes ra, @RequestParam(required = false) List<String> flag,
            @RequestParam(defaultValue = "60") int minutes) {
        try {
            Set<String> keys = flag == null ? Set.of() : new LinkedHashSet<>(flag);
            flags.set(p.getName(), key, keys, minutes);
            usage.event("platform", "my-demo", "USER_FLAG", "Scenario flags for " + key + ": " + (keys.isEmpty() ? "none" : String.join("+", keys)) + ", " + minutes + " min", p.getName(), null);
            ra.addFlashAttribute("msg", keys.isEmpty() ? "Scenario flags switched off for " + DemoFlags.VERTICALS.get(key) + "." : "Scenario flags saved for " + DemoFlags.VERTICALS.get(key) + ".");
        } catch (PlatformException e) { ra.addFlashAttribute("err", e.getMessage()); }
        return "redirect:/my-demo";
    }

    @PostMapping("/my-demo/service/{key}")
    public String saveService(@PathVariable String key, Principal p, RedirectAttributes ra, @RequestParam String mode,
            @RequestParam(defaultValue = "") String baseUrl, @RequestParam(defaultValue = "3000") int timeoutMs,
            @RequestParam(defaultValue = "0") int latencyMs, @RequestParam(defaultValue = "0") int errorPct,
            @RequestParam(defaultValue = "60") int minutes) {
        try {
            mine.saveExt(p.getName(), key, mode, baseUrl, timeoutMs, latencyMs, errorPct, minutes);
            usage.event("platform", "my-demo", "USER_SERVICE", "Own " + key + " service: " + mode + ("EXTERNAL".equalsIgnoreCase(mode) ? " " + baseUrl : ""), p.getName(), null);
            ra.addFlashAttribute("msg", "Saved your " + key + " service settings.");
        } catch (PlatformException e) { ra.addFlashAttribute("err", e.getMessage()); }
        return "redirect:/my-demo";
    }

    @PostMapping("/my-demo/preset/{name}")
    public String preset(@PathVariable String name, Principal p, RedirectAttributes ra) {
        String u = p.getName();
        try {
            switch (name) {
                case "slow" -> mine.save(u, UserDemoControls.ALL, 1500, 0, false, Set.of(), 60);
                case "flaky" -> mine.save(u, UserDemoControls.ALL, 300, 25, false, Set.of(), 60);
                case "drift" -> mine.save(u, UserDemoControls.ALL, 0, 0, true, Set.of(), 60);
                case "visual" -> mine.save(u, UserDemoControls.ALL, 0, 0, false, new LinkedHashSet<>(List.of(DemoControls.DEFECTS)), 60);
                case "payments-down" -> mine.saveExt(u, "payments", "BUILTIN", "", 3000, 0, 100, 60);
                default -> throw new PlatformException("Unknown preset.");
            }
            usage.event("platform", "my-demo", "USER_PRESET", "Own preset " + name, u, null);
            ra.addFlashAttribute("msg", "Applied '" + name + "' to your own requests for the next hour.");
        } catch (PlatformException e) { ra.addFlashAttribute("err", e.getMessage()); }
        return "redirect:/my-demo";
    }

    @PostMapping("/my-demo/reset")
    public String reset(Principal p, RedirectAttributes ra) {
        mine.clear(p.getName());
        flags.clear(p.getName());
        usage.event("platform", "my-demo", "USER_RESET", "Own demo settings cleared", p.getName(), null);
        ra.addFlashAttribute("msg", "All your own demo settings are cleared.");
        return "redirect:/my-demo";
    }

    /** Bank recurring payments helpers: the feature switch, make schedules due, and run what is due now. */
    @PostMapping("/my-demo/recurring/{action}")
    public String recurring(@PathVariable String action, Principal p, RedirectAttributes ra) {
        String u = p.getName();
        switch (action) {
            case "on" -> { featureFlags.setEnabled(u, "recurring-payments", true); ra.addFlashAttribute("msg", "Recurring payments are on for you."); }
            case "off" -> { featureFlags.setEnabled(u, "recurring-payments", false); ra.addFlashAttribute("msg", "Recurring payments are off for you: only one-time bill payments can be scheduled and your repeating schedules are paused."); }
            case "due" -> ra.addFlashAttribute("msg", "Made " + billPay.makeDueNow(u) + " of your active Bill Pay schedules due today.");
            case "run" -> ra.addFlashAttribute("msg", "Ran " + billPay.runDueForUser(u, LocalDate.now()) + " due payment(s). See Bill Pay history in the bank.");
            default -> ra.addFlashAttribute("err", "Unknown action.");
        }
        return "redirect:/my-demo";
    }
}
