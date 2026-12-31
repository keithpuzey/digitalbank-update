package io.digisic.bank.platform;

import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** The "Demo controls" page for administrators: the switches that make the demos behave like a test target. */
@Controller
public class DemoControlsController {

    private final DemoControls controls;
    private final VerticalSettings settings;
    private final ExternalServices external;
    private final VerticalRegistry registry;
    private final UsageService usage;
    @org.springframework.beans.factory.annotation.Autowired private io.digisic.bank.service.BillPayScheduler billPayScheduler;

    public DemoControlsController(DemoControls controls, VerticalSettings settings, ExternalServices external, VerticalRegistry registry, UsageService usage) {
        this.controls = controls; this.settings = settings; this.external = external; this.registry = registry; this.usage = usage;
    }

    @PostMapping("/admin/demo-controls/recurring/run")
    public String runRecurring(Principal p, RedirectAttributes ra) {
        int n = billPayScheduler.runDuePayments();
        usage.event("platform", "recurring-payments", "SCHEDULER_RUN", "Run now by " + p.getName() + ": " + n + " payment(s)", p.getName(), null);
        ra.addFlashAttribute("msg", "Ran the recurring payment scheduler: " + n + " due payment(s) processed.");
        return "redirect:/admin/demo-controls";
    }

    @GetMapping("/admin/demo-controls")
    public String page(Model model, Authentication auth, jakarta.servlet.http.HttpServletRequest req) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (VerticalDef v : registry.all()) {
            if (v.builtIn || "policy".equals(v.key)) continue;
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("v", v);
            VerticalSettings.Setting s = settings.get(v.key);
            r.put("s", s == null ? new VerticalSettings.Setting() : s);
            r.put("c", controls.get(v.key));
            rows.add(r);
        }
        model.addAttribute("rows", rows);
        model.addAttribute("defects", DemoControls.DEFECTS);
        model.addAttribute("presets", DemoControls.PRESETS);
        List<Map<String, Object>> svcs = new ArrayList<>();
        for (ExternalServices.Def d : external.defs()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("d", d); m.put("c", external.config(d.key()));
            svcs.add(m);
        }
        model.addAttribute("services", svcs);
        model.addAttribute("calls", external.recent(25));
        model.addAttribute("user", auth.getName());
        model.addAttribute("extBase", req.getScheme() + "://" + req.getServerName() + ("https".equals(req.getScheme()) && req.getServerPort() == 443 || "http".equals(req.getScheme()) && req.getServerPort() == 80 ? "" : ":" + req.getServerPort()) + req.getContextPath() + "/ext");
        return "demo/controls";
    }

    @PostMapping("/admin/demo-controls/vertical/{vk}")
    public String saveVertical(@PathVariable String vk, Principal p, RedirectAttributes ra,
            @RequestParam(defaultValue = "false") boolean enabled, @RequestParam(defaultValue = "0") int latencyMs,
            @RequestParam(defaultValue = "0") int errorPct, @RequestParam(defaultValue = "0") int capacity,
            @RequestParam(defaultValue = "false") boolean drift, @RequestParam(required = false) List<String> defect) {
        try {
            settings.update(vk, enabled, latencyMs, errorPct, p.getName());
            controls.save(vk, capacity, drift, defect == null ? Set.of() : new LinkedHashSet<>(defect), p.getName());
            usage.event("platform", "demo-controls", "CONTROL_CHANGE", vk + ": enabled=" + enabled + ", " + latencyMs + " ms, " + errorPct + "% errors, capacity " + capacity
                    + ", drift=" + drift + ", defects=" + (defect == null ? "none" : String.join("+", defect)), p.getName(), null);
            ra.addFlashAttribute("msg", "Saved " + registry.get(vk).name + ".");
        } catch (PlatformException e) { ra.addFlashAttribute("err", e.getMessage()); }
        return "redirect:/admin/demo-controls";
    }

    @PostMapping("/admin/demo-controls/service/{key}")
    public String saveService(@PathVariable String key, Principal p, RedirectAttributes ra, @RequestParam String mode,
            @RequestParam(defaultValue = "") String baseUrl, @RequestParam(defaultValue = "3000") int timeoutMs,
            @RequestParam(defaultValue = "0") int latencyMs, @RequestParam(defaultValue = "0") int errorPct) {
        try {
            external.save(key, mode, baseUrl, timeoutMs, latencyMs, errorPct, p.getName());
            usage.event("platform", "demo-controls", "SERVICE_CHANGE", key + ": " + mode + " " + baseUrl + ", " + latencyMs + " ms, " + errorPct + "% failures", p.getName(), null);
            ra.addFlashAttribute("msg", "Saved the " + key + " service.");
        } catch (PlatformException e) { ra.addFlashAttribute("err", e.getMessage()); }
        return "redirect:/admin/demo-controls";
    }

    @PostMapping("/admin/demo-controls/preset/{name}")
    public String preset(@PathVariable String name, Principal p, RedirectAttributes ra) {
        try {
            controls.applyPreset(name, p.getName());
            usage.event("platform", "demo-controls", "PRESET", "Preset " + name, p.getName(), null);
            ra.addFlashAttribute("msg", "Applied the '" + name + "' preset.");
        } catch (PlatformException e) { ra.addFlashAttribute("err", e.getMessage()); }
        return "redirect:/admin/demo-controls";
    }
}
