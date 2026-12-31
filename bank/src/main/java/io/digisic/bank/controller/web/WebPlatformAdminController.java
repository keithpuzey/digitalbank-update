package io.digisic.bank.controller.web;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.flywaydb.core.api.MigrationInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.digisic.bank.platform.*;
import io.digisic.bank.service.AdminService;

/**
 * The platform admin console: cross-vertical usage and reports plus overarching administration
 * (enable/disable verticals, fault injection, schema status, demo data). ROLE_ADMIN only (see MultiHttpSecurityConfig).
 */
@Controller
@RequestMapping("/admin/platform")
public class WebPlatformAdminController extends WebCommonController {

    @Autowired private VerticalRegistry registry;
    @Autowired private VerticalSettings settings;
    @Autowired private PlatformReports reports;
    @Autowired private DemoDataService demo;
    @Autowired private SchemaVerifier verifier;
    @Autowired private PlatformMigrator flyway;
    @Autowired private AdminService adminService;
    @Autowired private UsageService usage;

    /** The demo list for the console's left menu, on every page. */
    @ModelAttribute("platformVerticals")
    public List<VerticalDef> platformVerticals() { return new ArrayList<>(registry.all()); }

    // -------------------------------------------------------------- Digital Bank operations

    @GetMapping("/bank")
    public String bank(Principal principal, Model model) {
        setDisplayDefaults(principal, model);
        try {
            model.addAllAttributes(adminService.dashboard());
        } catch (Exception ignored) { /* banking figures are a bonus; never block the console */ }
        model.addAttribute("pageTitle", "Digital Bank operations");
        return "admin/platform/bank";
    }

    // -------------------------------------------------------------- overview

    @GetMapping({"", "/"})
    public String overview(Principal principal, Model model, @RequestParam(defaultValue = "7d") String range,
                           @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        setDisplayDefaults(principal, model);
        LocalDate[] r = range(range, from, to);
        Timestamp[] w = PlatformReports.window(r[0], r[1]);
        usage.flush();
        List<Map<String, Object>> summary = reports.summary(w[0], w[1]);
        List<Map<String, Object>> cards = new ArrayList<>();
        for (Map<String, Object> s : summary) {
            VerticalDef v = registry.get((String) s.get("key"));
            Map<String, Object> c = new LinkedHashMap<>(s);
            c.put("v", v);
            c.put("setting", settings.get(v.key));
            cards.add(c);
        }
        Map<String, Object> totals = reports.totals(summary);
        totals.put("users", reports.distinctUsers(w[0], w[1], null));
        model.addAttribute("cards", cards);
        model.addAttribute("totals", totals);
        model.addAttribute("topEndpoints", reports.topEndpoints(w[0], w[1], null, 8));
        model.addAttribute("statusMix", reports.statusMix(w[0], w[1], null));
        model.addAllAttributes(rangeModel(range, r));
        model.addAttribute("pageTitle", "Platform Console");
        return "admin/platform/overview";
    }

    // -------------------------------------------------------- vertical detail

    @GetMapping("/verticals/{vk}")
    public String vertical(@PathVariable String vk, Principal principal, Model model, @RequestParam(defaultValue = "7d") String range,
                           @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        VerticalDef v = registry.get(vk);
        if (v == null) throw new PlatformException("Unknown vertical.", 404);
        setDisplayDefaults(principal, model);
        LocalDate[] r = range(range, from, to);
        Timestamp[] w = PlatformReports.window(r[0], r[1]);
        usage.flush();
        List<Map<String, Object>> summary = reports.summary(w[0], w[1]);
        Map<String, Object> mine = null;
        for (Map<String, Object> s : summary) if (vk.equals(s.get("key"))) mine = s;
        model.addAttribute("v", v);
        model.addAttribute("s", mine);
        model.addAttribute("setting", settings.get(vk));
        model.addAttribute("endpoints", reports.topEndpoints(w[0], w[1], vk, 12));
        model.addAttribute("users", reports.topUsers(w[0], w[1], vk, 10));
        model.addAttribute("events", reports.eventsByType(w[0], w[1], vk, 12));
        model.addAttribute("statusMix", reports.statusMix(w[0], w[1], vk));
        model.addAttribute("counts", reports.entityCounts(v));
        model.addAllAttributes(rangeModel(range, r));
        model.addAttribute("pageTitle", v.name + " usage");
        return "admin/platform/vertical";
    }

    // ---------------------------------------------------------------- reports

    @GetMapping("/reports")
    public String reportPage(Principal principal, Model model, @RequestParam(defaultValue = "30d") String range,
                             @RequestParam(required = false) String from, @RequestParam(required = false) String to,
                             @RequestParam(required = false) String vertical, @RequestParam(defaultValue = "false") boolean hourly,
                             @RequestParam(defaultValue = "true") boolean split, @RequestParam(defaultValue = "requests") String metric) {
        setDisplayDefaults(principal, model);
        LocalDate[] r = range(range, from, to);
        boolean hr = hourly && r[0].plusDays(3).isAfter(r[1]);
        String vk = vertical == null || vertical.isBlank() ? null : vertical;
        Timestamp[] w = PlatformReports.window(r[0], r[1]);
        usage.flush();
        List<Map<String, Object>> rows = reports.report(hr, w[0], w[1], vk, split);
        model.addAttribute("rows", rows);
        model.addAttribute("vertical", vk);
        model.addAttribute("hourly", hr);
        model.addAttribute("split", split);
        model.addAttribute("metric", PlatformReports.METRICS.contains(metric) ? metric : "requests");
        model.addAttribute("metrics", PlatformReports.METRICS);
        model.addAttribute("allVerticals", registry.all());
        model.addAttribute("endpoints", reports.topEndpoints(w[0], w[1], vk, 15));
        model.addAttribute("events", reports.eventsByType(w[0], w[1], vk, 15));
        model.addAllAttributes(rangeModel(range, r));
        model.addAttribute("pageTitle", "Reports");
        return "admin/platform/reports";
    }

    @GetMapping(value = "/reports/export.csv")
    public ResponseEntity<byte[]> exportCsv(@RequestParam(defaultValue = "30d") String range, @RequestParam(required = false) String from,
                                            @RequestParam(required = false) String to, @RequestParam(required = false) String vertical,
                                            @RequestParam(defaultValue = "false") boolean hourly, @RequestParam(defaultValue = "true") boolean split) {
        LocalDate[] r = range(range, from, to);
        boolean hr = hourly && r[0].plusDays(3).isAfter(r[1]);
        Timestamp[] w = PlatformReports.window(r[0], r[1]);
        usage.flush();
        List<Map<String, Object>> rows = reports.report(hr, w[0], w[1], vertical == null || vertical.isBlank() ? null : vertical, split);
        StringBuilder sb = new StringBuilder("period,vertical,requests,errors,error_rate_pct,avg_ms,active_users,business_events,revenue\n");
        for (Map<String, Object> m : rows) {
            sb.append(csv(m.get("bucket"))).append(',').append(csv(m.get("vertical"))).append(',').append(m.get("requests")).append(',')
              .append(m.get("errors")).append(',').append(m.get("errorRate")).append(',').append(m.get("avgMs")).append(',')
              .append(m.get("users")).append(',').append(m.get("events")).append(',').append(((BigDecimal) m.get("revenue")).toPlainString()).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"platform-usage-" + r[0] + "_" + r[1] + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String csv(Object o) {
        String s = o == null ? "" : o.toString();
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) s = "'" + s; // neutralise spreadsheet formulas
        return s.contains(",") || s.contains("\"") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }

    @GetMapping("/data/timeseries")
    @ResponseBody
    public PlatformReports.Series timeseries(@RequestParam(defaultValue = "requests") String metric, @RequestParam(required = false) String vertical,
                                             @RequestParam(defaultValue = "true") boolean split, @RequestParam(defaultValue = "7d") String range,
                                             @RequestParam(required = false) String from, @RequestParam(required = false) String to,
                                             @RequestParam(defaultValue = "false") boolean hourly) {
        LocalDate[] r = range(range, from, to);
        boolean hr = (hourly || "today".equals(range)) && r[0].plusDays(3).isAfter(r[1]);
        Timestamp[] w = PlatformReports.window(r[0], r[1]);
        usage.flush();
        return reports.timeseries(metric, hr, w[0], w[1], vertical == null || vertical.isBlank() ? null : vertical, split);
    }


    // ------------------------------------------------------------ audit and insights

    @Autowired private io.digisic.bank.platform.ExternalServices external;

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    @GetMapping("/audit")
    public String audit(Principal principal, Model model, @RequestParam(defaultValue = "7d") String range,
                        @RequestParam(required = false) String from, @RequestParam(required = false) String to,
                        @RequestParam(required = false) String vertical, @RequestParam(required = false) String user,
                        @RequestParam(required = false) String type, @RequestParam(required = false) String q,
                        @RequestParam(defaultValue = "false") boolean failures) {
        setDisplayDefaults(principal, model);
        LocalDate[] r = range(range, from, to);
        Timestamp[] w = PlatformReports.window(r[0], r[1]);
        usage.flush();
        String vk = blankToNull(vertical);
        model.addAttribute("rows", reports.audit(w[0], w[1], vk, blankToNull(user), blankToNull(type), blankToNull(q), failures, 500));
        model.addAttribute("totals", reports.auditTotals(w[0], w[1]));
        model.addAttribute("types", reports.auditTypes(w[0], w[1]));
        model.addAttribute("allVerticals", registry.all());
        model.addAttribute("vertical", vk); model.addAttribute("user", blankToNull(user)); model.addAttribute("type", blankToNull(type));
        model.addAttribute("q", blankToNull(q)); model.addAttribute("failures", failures);
        model.addAllAttributes(rangeModel(range, r));
        model.addAttribute("pageTitle", "Audit");
        return "admin/platform/audit";
    }

    @GetMapping("/audit/export.csv")
    public ResponseEntity<byte[]> auditCsv(@RequestParam(defaultValue = "7d") String range, @RequestParam(required = false) String from,
                                           @RequestParam(required = false) String to, @RequestParam(required = false) String vertical,
                                           @RequestParam(required = false) String user, @RequestParam(required = false) String type,
                                           @RequestParam(required = false) String q, @RequestParam(defaultValue = "false") boolean failures) {
        LocalDate[] r = range(range, from, to);
        Timestamp[] w = PlatformReports.window(r[0], r[1]);
        usage.flush();
        List<Map<String, Object>> rows = reports.audit(w[0], w[1], blankToNull(vertical), blankToNull(user), blankToNull(type), blankToNull(q), failures, 20000);
        StringBuilder sb = new StringBuilder("time,source,vertical,user,type,target,detail,amount,result,where\n");
        for (Map<String, Object> m : rows) {
            sb.append(csv(m.get("time"))).append(',').append(csv(m.get("source"))).append(',').append(csv(m.get("vertical"))).append(',')
              .append(csv(m.get("user"))).append(',').append(csv(m.get("type"))).append(',').append(csv(m.get("target"))).append(',')
              .append(csv(m.get("detail"))).append(',').append(m.get("amount") == null ? "" : ((BigDecimal) m.get("amount")).toPlainString()).append(',')
              .append(Boolean.TRUE.equals(m.get("ok")) ? "ok" : "failed").append(',').append(csv(m.get("where"))).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"platform-audit-" + r[0] + "_" + r[1] + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/insights")
    public String insights(Principal principal, Model model, @RequestParam(defaultValue = "30d") String range,
                           @RequestParam(required = false) String from, @RequestParam(required = false) String to,
                           @RequestParam(required = false) String vertical) {
        setDisplayDefaults(principal, model);
        LocalDate[] r = range(range, from, to);
        Timestamp[] w = PlatformReports.window(r[0], r[1]);
        usage.flush();
        String vk = blankToNull(vertical);
        model.addAttribute("vertical", vk);
        model.addAttribute("allVerticals", registry.all());
        model.addAttribute("locations", reports.locationTable(w[0], w[1], vk, 15));
        model.addAttribute("users", reports.userActivity(w[0], w[1], 15));
        model.addAttribute("endpoints", reports.topEndpoints(w[0], w[1], vk, 10));
        model.addAttribute("schedules", reports.scheduleStates());
        model.addAttribute("statusMix", reports.statusMix(w[0], w[1], vk));
        java.util.Map<String, long[]> svc = new java.util.TreeMap<>();
        for (io.digisic.bank.platform.ExternalServices.Call c : external.recent(200)) {
            long[] a = svc.computeIfAbsent(c.getService() + " / " + c.getOutcome(), k -> new long[2]);
            a[0]++; a[1] += c.getMs();
        }
        List<Map<String, Object>> calls = new ArrayList<>();
        svc.forEach((k, a) -> { Map<String, Object> m = new LinkedHashMap<>(); m.put("what", k); m.put("count", a[0]); m.put("avgMs", a[1] / Math.max(1, a[0])); calls.add(m); });
        model.addAttribute("serviceCalls", calls);
        model.addAllAttributes(rangeModel(range, r));
        model.addAttribute("pageTitle", "Insights");
        return "admin/platform/insights";
    }

    @GetMapping("/data/locations")
    @ResponseBody
    public PlatformReports.Series dataLocations(@RequestParam(defaultValue = "30d") String range, @RequestParam(required = false) String from,
                                                @RequestParam(required = false) String to, @RequestParam(required = false) String vertical) {
        LocalDate[] r = range(range, from, to);
        Timestamp[] w = PlatformReports.window(r[0], r[1]);
        usage.flush();
        return reports.visitsByLocation(w[0], w[1], blankToNull(vertical), 7);
    }

    @GetMapping("/data/hours")
    @ResponseBody
    public PlatformReports.Series dataHours(@RequestParam(defaultValue = "30d") String range, @RequestParam(required = false) String from,
                                            @RequestParam(required = false) String to, @RequestParam(required = false) String vertical) {
        LocalDate[] r = range(range, from, to);
        Timestamp[] w = PlatformReports.window(r[0], r[1]);
        usage.flush();
        return reports.hourOfDay(w[0], w[1], blankToNull(vertical));
    }

    @GetMapping("/data/recurring")
    @ResponseBody
    public PlatformReports.Series dataRecurring(@RequestParam(defaultValue = "30d") String range, @RequestParam(required = false) String from,
                                                @RequestParam(required = false) String to) {
        LocalDate[] r = range(range, from, to);
        Timestamp[] w = PlatformReports.window(r[0], r[1]);
        return reports.recurringPayments(w[0], w[1]);
    }

    // ---------------------------------------------------------- administration

    @GetMapping("/settings")
    public String settingsPage(Principal principal, Model model) {
        setDisplayDefaults(principal, model);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (VerticalDef v : registry.all()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("v", v);
            m.put("setting", settings.get(v.key));
            rows.add(m);
        }
        List<Map<String, Object>> migrations = new ArrayList<>();
        for (MigrationInfo mi : flyway.info().all()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("version", mi.getVersion() == null ? "" : mi.getVersion().toString());
            m.put("description", mi.getDescription());
            m.put("state", mi.getState().getDisplayName());
            m.put("ok", mi.getState().isApplied());
            m.put("installedOn", mi.getInstalledOn());
            migrations.add(m);
        }
        MigrationInfo current = flyway.current();
        model.addAttribute("rows", rows);
        model.addAttribute("migrations", migrations);
        model.addAttribute("schemaVersion", current == null ? "none" : current.getVersion().toString());
        model.addAttribute("pending", flyway.pending());
        model.addAttribute("checks", verifier.last());
        model.addAttribute("tableCounts", reports.tableCounts());
        model.addAttribute("pageTitle", "Platform administration");
        return "admin/platform/settings";
    }

    @PostMapping("/settings/vertical/{vk}")
    public String saveVertical(@PathVariable String vk, Principal principal, RedirectAttributes flash,
                               @RequestParam(defaultValue = "false") boolean enabled, @RequestParam(defaultValue = "0") int latencyMs,
                               @RequestParam(defaultValue = "0") int errorPct) {
        VerticalDef v = registry.get(vk);
        if (v == null) throw new PlatformException("Unknown vertical.", 404);
        settings.update(vk, v.builtIn || enabled, latencyMs, errorPct, principal.getName());
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, v.name + " settings saved.");
        return "redirect:/admin/platform/settings";
    }

    @PostMapping("/settings/clear-faults")
    public String clearFaults(Principal principal, RedirectAttributes flash) {
        settings.clearFaults(principal.getName());
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "All injected latency and errors have been removed.");
        return "redirect:/admin/platform/settings";
    }

    @PostMapping("/settings/vertical/{vk}/reset")
    public String reset(@PathVariable String vk, Principal principal, RedirectAttributes flash) {
        VerticalDef v = registry.get(vk);
        if (v == null || v.builtIn) throw new PlatformException("Nothing to reset for this vertical.", 400);
        demo.reset(vk, principal.getName());
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, v.name + " data was reset to the demo catalogue.");
        return "redirect:/admin/platform/settings";
    }

    @PostMapping("/settings/vertical/{vk}/reconcile")
    public String reconcile(@PathVariable String vk, RedirectAttributes flash) {
        demo.reconcile(vk);
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Counters recalculated for " + vk + ".");
        return "redirect:/admin/platform/settings";
    }

    @PostMapping("/settings/history/generate")
    public String generateHistory(@RequestParam(defaultValue = "14") int days, RedirectAttributes flash) {
        usage.flush();
        Map<String, Integer> r = demo.generateUsageHistory(days);
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Generated " + r.get("requests") + " requests and " + r.get("events") + " business events over " + Math.max(1, Math.min(days, 60)) + " days.");
        return "redirect:/admin/platform/settings";
    }

    @PostMapping("/settings/history/purge-synthetic")
    public String purgeSynthetic(RedirectAttributes flash) {
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Removed " + demo.purgeSynthetic() + " generated usage rows.");
        return "redirect:/admin/platform/settings";
    }

    @PostMapping("/settings/history/purge-all")
    public String purgeAll(RedirectAttributes flash) {
        usage.flush();
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Removed " + demo.purgeAllUsage() + " usage rows.");
        return "redirect:/admin/platform/settings";
    }

    @PostMapping("/settings/schema/migrate")
    public String migrate(RedirectAttributes flash) {
        int before = flyway.migrate();
        verifier.verify();
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, before == 0 ? "Schemas are already up to date." : "Applied " + before + " migration(s).");
        return "redirect:/admin/platform/settings";
    }

    @PostMapping("/settings/schema/verify")
    public String verify(RedirectAttributes flash) {
        long bad = verifier.verify().stream().filter(c -> !c.isOk()).count();
        if (bad == 0) flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Schema check passed.");
        else flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, bad + " table(s) do not match the vertical definitions.");
        return "redirect:/admin/platform/settings";
    }

    // ---------------------------------------------------------------- helpers

    private static LocalDate[] range(String range, String from, String to) {
        LocalDate today = LocalDate.now();
        switch (range == null ? "7d" : range) {
            case "today": return new LocalDate[] { today, today };
            case "30d": return new LocalDate[] { today.minusDays(29), today };
            case "60d": return new LocalDate[] { today.minusDays(59), today };
            case "custom":
                try {
                    LocalDate f = LocalDate.parse(from), t = LocalDate.parse(to);
                    if (t.isBefore(f)) { LocalDate x = f; f = t; t = x; }
                    if (f.plusDays(120).isBefore(t)) f = t.minusDays(120);
                    return new LocalDate[] { f, t };
                } catch (DateTimeParseException | NullPointerException e) {
                    return new LocalDate[] { today.minusDays(6), today };
                }
            default: return new LocalDate[] { today.minusDays(6), today };
        }
    }

    private static Map<String, Object> rangeModel(String range, LocalDate[] r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("range", range == null ? "7d" : range);
        m.put("from", r[0].toString());
        m.put("to", r[1].toString());
        return m;
    }

    @ExceptionHandler(PlatformException.class)
    public String handle(PlatformException ex, Principal principal, Model model, jakarta.servlet.http.HttpServletResponse res) {
        res.setStatus(ex.getStatus());
        if (principal != null) setDisplayDefaults(principal, model);
        model.addAttribute("message", ex.getMessage());
        model.addAttribute("status", ex.getStatus());
        model.addAttribute("pageTitle", "Sorry");
        return "vertical/message";
    }
}
