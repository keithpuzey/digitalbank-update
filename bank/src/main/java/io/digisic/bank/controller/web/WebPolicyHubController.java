package io.digisic.bank.controller.web;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * DigiPolicy Hub: a public, login-free knowledge-base website (policies, controls, procedures, articles, frameworks)
 * with its own look. Everything is read from the kb_* tables that the "policy" vertical seeds. Visitors can browse,
 * search, follow cross-references, filter by industry lens, acknowledge a policy, request an exception and rate articles
 * without signing in.
 */
@Controller
@RequestMapping("/policy")
public class WebPolicyHubController {

    // ------------------------------------------------------------------ view types (public fields for Thymeleaf)

    public static class Lens {
        public final String code, name, slug, regulators, description;
        public int nodes;
        Lens(String code, String name, String regulators, String description) {
            this.code = code; this.name = name; this.slug = name.toLowerCase(Locale.ROOT).replace(' ', '-');
            this.regulators = regulators; this.description = description;
        }
    }

    public static class Item {
        public String type, typeLabel, code, title, summary, meta, badge, badgeClass, icon, path, extra;
        public long id;
        public List<Lens> lenses = new ArrayList<>();
    }

    public static class Rel { public String relation; public Item item; }
    public static class Section { public String heading; public List<Item> items = new ArrayList<>(); }
    public static class Crumb { public final String label, path; Crumb(String l, String p) { label = l; path = p; } }
    public static class Fact { public final String label, value, path; Fact(String l, String v, String p) { label = l; value = v; path = p; } }
    public static class Opt { public String label, href; public boolean active; }
    public static class Facet { public String title; public List<Opt> opts = new ArrayList<>(); }

    public static class Node {
        public String type, typeLabel, code, title, summary, badge, badgeClass, icon, intro;
        public long id;
        public List<String> body = new ArrayList<>(), steps = new ArrayList<>();
        public List<Crumb> crumbs = new ArrayList<>();
        public List<Fact> facts = new ArrayList<>();
        public List<Lens> lenses = new ArrayList<>();
        public List<Section> sections = new ArrayList<>();
        public List<Rel> related = new ArrayList<>(), referencedBy = new ArrayList<>();
        public List<Item> frameworks = new ArrayList<>();
        public boolean canAck, canException, canFeedback;
        public Long exceptionPolicy, exceptionControl;
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    static class Missing extends RuntimeException { Missing() { super("not found", null, false, false); } }

    // ------------------------------------------------------------------ static knowledge about the tables

    private static final class T {
        final String key, table, label, plural, singular, tagCol, summaryCol, listPath;
        final String[] search;
        T(String key, String table, String label, String singular, String plural, String tagCol, String summaryCol, String listPath, String... search) {
            this.key = key; this.table = table; this.label = label; this.singular = singular; this.plural = plural;
            this.tagCol = tagCol; this.summaryCol = summaryCol; this.listPath = listPath; this.search = search;
        }
    }

    private static final Map<String, T> TYPES = new LinkedHashMap<>();
    static {
        TYPES.put("domain", new T("domain", "kb_domain", "name", "Domain", "Domains", "domain_id", "summary", "domains", "code", "name", "summary", "lenses"));
        TYPES.put("policy", new T("policy", "kb_policy", "title", "Policy", "Policies", "policy_id", "summary", "policies", "code", "title", "summary", "body", "lenses"));
        TYPES.put("control", new T("control", "kb_control", "title", "Control", "Controls", "control_id", "description", "controls", "code", "title", "description", "lenses"));
        TYPES.put("procedure", new T("procedure", "kb_procedure", "title", "Procedure", "Procedures", "procedure_id", null, "procedures", "code", "title", "steps", "lenses"));
        TYPES.put("article", new T("article", "kb_article", "title", "Article", "Knowledge articles", "article_id", "body", "knowledge", "code", "title", "body", "lenses"));
        TYPES.put("framework", new T("framework", "kb_framework", "name", "Framework", "Frameworks", null, "description", "frameworks", "code", "name", "issuer", "description"));
    }

    private static final Map<String, T> BY_LIST = new LinkedHashMap<>();
    static { for (T t : TYPES.values()) BY_LIST.put(t.listPath, t); }

    /** list filter parameter -> column, per type */
    private static final Map<String, Map<String, String>> FILTERS = Map.of(
            "policy", Map.of("domain", "domain_id", "status", "lifecycle"),
            "control", Map.of("type", "control_type", "risk", "risk_level", "framework", "framework_id", "policy", "policy_id"),
            "procedure", Map.of("control", "control_id"),
            "article", Map.of("category", "category", "policy", "policy_id"));

    private static final List<Lens> LENSES = List.of(
            new Lens("ENT", "Enterprise", "Board, internal audit, ISO bodies", "Conduct, access, resilience and third-party risk that apply to every organisation."),
            new Lens("FIN", "Finance", "SOX, FCA, FinCEN, PCI SSC", "Payments, anti-money laundering, financial reporting and cardholder data."),
            new Lens("HLT", "Healthcare", "HIPAA, CQC, FDA", "Patient safety, medicines management and health information privacy."),
            new Lens("RET", "Retail", "Trading standards, FSA, PCI SSC", "Product safety, pricing, loss prevention and supplier standards."),
            new Lens("PUB", "Public Sector", "Audit office, FOI regulators", "Accountability, transparency and the proper use of public funds."),
            new Lens("TEC", "Technology", "NIST, ISO, CISA", "Secure software delivery, cloud and incident response."));

    private static final Map<String, String> ICONS = Map.of(
            "SEC", "M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z",
            "PRV", "M6 11h12v9H6zM8 11V8a4 4 0 018 0v3",
            "FIN", "M12 3v18M16 7H10a2.5 2.5 0 000 5h4a2.5 2.5 0 010 5H8",
            "CLN", "M3 12h4l2-5 4 10 2-5h6",
            "RET", "M4 5h2l2 10h9l2-7H7",
            "TPR", "M10 14a4 4 0 005.7 0l3-3a4 4 0 00-5.7-5.7l-1 1M14 10a4 4 0 00-5.7 0l-3 3a4 4 0 005.7 5.7l1-1",
            "BCM", "M20 12a8 8 0 11-3-6.2M20 4v5h-5",
            "ETH", "M12 4v16M5 20h14M6 7h12");
    private static final String ICON_DEFAULT = "M6 3h9l4 4v14H6zM14 3v5h5";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final JdbcTemplate jdbc;

    public WebPolicyHubController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @ExceptionHandler(Missing.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String missing(Model m) {
        common(m, "Page not found", "");
        return "policyhub/notfound";
    }

    private void common(Model m, String title, String active) {
        m.addAttribute("pageTitle", title + " | DigiPolicy Hub");
        m.addAttribute("active", active);
    }

    // ------------------------------------------------------------------ home

    @GetMapping({ "", "/" })
    public String home(Model m) {
        common(m, "Every policy and control in one connected hub", "");
        long[] n = new long[5];
        String[] tables = { "kb_domain", "kb_policy", "kb_control", "kb_procedure", "kb_xref" };
        for (int i = 0; i < tables.length; i++) n[i] = count("SELECT COUNT(*) FROM " + tables[i]);
        m.addAttribute("nDomains", n[0]);
        m.addAttribute("nPolicies", n[1]);
        m.addAttribute("nControls", n[2]);
        m.addAttribute("nProcedures", n[3]);
        m.addAttribute("nLinks", n[4]);

        List<Item> domains = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList("SELECT * FROM kb_domain ORDER BY name")) {
            Item d = item(TYPES.get("domain"), r);
            long id = ((Number) r.get("id")).longValue();
            long p = count("SELECT COUNT(*) FROM kb_policy WHERE domain_id = ?", id);
            long c = count("SELECT COUNT(*) FROM kb_control c JOIN kb_policy p ON p.id = c.policy_id WHERE p.domain_id = ?", id);
            d.meta = p + (p == 1 ? " policy" : " policies") + " \u00b7 " + c + (c == 1 ? " control" : " controls");
            domains.add(d);
        }
        m.addAttribute("domains", domains);
        m.addAttribute("lenses", lensesWithCounts());
        m.addAttribute("policies", byCodes("policy", "POL-SEC-02", "POL-PRV-02", "POL-FIN-02", "POL-RET-01"));
        m.addAttribute("articles", byCodes("article", "KB-001", "KB-008", "KB-009", "KB-006"));
        return "policyhub/home";
    }

    @GetMapping("/industries")
    public String industries(Model m) {
        common(m, "Industry lenses", "industries");
        m.addAttribute("lenses", lensesWithCounts());
        return "policyhub/industries";
    }

    // ------------------------------------------------------------------ lists and search

    @GetMapping("/{list:domains|policies|controls|procedures|knowledge|frameworks}")
    public String list(@PathVariable String list, @RequestParam Map<String, String> params, Model m) {
        T t = BY_LIST.get(list);
        common(m, t.plural, list.equals("knowledge") ? "knowledge" : list);
        String lens = params.get("lens");
        List<Item> items = query(t, params);
        m.addAttribute("kicker", t.plural);
        m.addAttribute("heading", heading(t));
        m.addAttribute("intro", intro(t));
        m.addAttribute("items", items);
        m.addAttribute("total", items.size());
        m.addAttribute("showType", false);
        m.addAttribute("facets", facets(t, "/policy/" + list, params));
        m.addAttribute("q", "");
        m.addAttribute("lensActive", lens == null || lens.isBlank() ? null : lensByCode(lens));
        m.addAttribute("clearPath", "/policy/" + list);
        return "policyhub/list";
    }

    @GetMapping("/search")
    public String search(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) String lens,
                         @RequestParam(required = false) String type, Model m) {
        common(m, q.isBlank() ? "Search" : "Search: " + q, "");
        Map<String, String> p = new LinkedHashMap<>();
        if (!q.isBlank()) p.put("q", q.trim());
        if (lens != null && !lens.isBlank()) p.put("lens", lens);
        List<Item> items = new ArrayList<>();
        Map<String, Integer> perType = new LinkedHashMap<>();
        for (T t : TYPES.values()) {
            List<Item> found = query(t, p);
            perType.put(t.key, found.size());
            if (type == null || type.isBlank() || type.equals(t.key)) items.addAll(found);
        }
        m.addAttribute("kicker", "Search");
        m.addAttribute("heading", q.isBlank() ? "Search the hub" : "Results for \u201c" + q.trim() + "\u201d");
        m.addAttribute("intro", "Search covers every domain, policy, control, procedure, article and framework.");
        m.addAttribute("items", items);
        m.addAttribute("total", items.size());
        m.addAttribute("showType", true);
        List<Facet> facets = new ArrayList<>();
        Facet ft = new Facet();
        ft.title = "Type";
        ft.opts.add(opt("All", "/policy/search", p, "type", null, type == null || type.isBlank()));
        for (T t : TYPES.values()) ft.opts.add(opt(t.plural + " (" + perType.get(t.key) + ")", "/policy/search", p, "type", t.key, t.key.equals(type)));
        facets.add(ft);
        Map<String, String> withType = new LinkedHashMap<>(p);
        if (type != null && !type.isBlank()) withType.put("type", type);
        facets.add(lensFacet("/policy/search", withType));
        m.addAttribute("facets", facets);
        m.addAttribute("q", q);
        m.addAttribute("lensActive", lens == null || lens.isBlank() ? null : lensByCode(lens));
        m.addAttribute("clearPath", "/policy/search");
        return "policyhub/list";
    }

    // ------------------------------------------------------------------ lens page

    @GetMapping("/lens/{code}")
    public String lens(@PathVariable String code, Model m) {
        Lens l = lensByCode(code);
        if (l == null) throw new Missing();
        common(m, l.name + " lens", "industries");
        Node n = new Node();
        n.type = "lens"; n.typeLabel = "Industry lens"; n.title = l.name; n.code = l.code;
        n.summary = l.description;
        n.facts.add(new Fact("Typical regulators", l.regulators, null));
        n.crumbs.add(new Crumb("Home", "/policy"));
        n.crumbs.add(new Crumb("Industries", "/policy/industries"));
        n.crumbs.add(new Crumb(l.name, null));
        n.lenses.add(l);
        Map<String, String> p = Map.of("lens", l.code);
        for (String k : List.of("domain", "policy", "control", "procedure", "article")) {
            T t = TYPES.get(k);
            Section s = new Section();
            s.heading = t.plural + " tagged " + l.name;
            s.items = query(t, p);
            if (!s.items.isEmpty()) n.sections.add(s);
        }
        m.addAttribute("n", n);
        m.addAttribute("lenses", lensesWithCounts());
        m.addAttribute("done", null);
        return "policyhub/node";
    }

    // ------------------------------------------------------------------ detail pages

    @GetMapping("/{type:domain|policy|control|procedure|article|framework}/{id:\\d+}")
    public String node(@PathVariable String type, @PathVariable long id, @RequestParam(required = false) String done, Model m) {
        T t = TYPES.get(type);
        Map<String, Object> r = row(t.table, id);
        if (r == null) throw new Missing();
        Item self = item(t, r);
        Node n = new Node();
        n.type = type; n.typeLabel = t.singular; n.id = id; n.code = self.code; n.title = self.title;
        n.summary = self.summary; n.badge = self.badge; n.badgeClass = self.badgeClass; n.icon = self.icon; n.lenses = self.lenses;
        n.crumbs.add(new Crumb("Home", "/policy"));
        switch (type) {
            case "domain" -> {
                n.summary = str(r, "summary");
                n.crumbs.add(new Crumb("Domains", "/policy/domains"));
                n.facts.add(new Fact("Owner", str(r, "owner"), null));
                n.sections.add(section("Policies in this domain", TYPES.get("policy"), "SELECT * FROM kb_policy WHERE domain_id = ? ORDER BY code", id));
            }
            case "policy" -> {
                Map<String, Object> d = row("kb_domain", num(r, "domain_id"));
                crumbDomain(n, d);
                n.facts.add(new Fact("Lifecycle", str(r, "lifecycle"), null));
                n.facts.add(new Fact("Version", str(r, "version"), null));
                n.facts.add(new Fact("Owner", str(r, "owner"), null));
                n.facts.add(new Fact("Next review", day(r.get("review_due")), null));
                n.facts.add(new Fact("Domain", str(d, "name"), "/policy/domain/" + id(d)));
                n.summary = str(r, "summary");
                String stmt = str(r, "body");
                if (stmt.startsWith(n.summary)) stmt = stmt.substring(n.summary.length()).trim();
                if (!stmt.isEmpty()) n.body.add(stmt);
                n.sections.add(section("Controls under this policy", TYPES.get("control"), "SELECT * FROM kb_control WHERE policy_id = ? ORDER BY code", id));
                n.sections.add(section("Guidance and articles", TYPES.get("article"), "SELECT * FROM kb_article WHERE policy_id = ? ORDER BY code", id));
                for (Map<String, Object> f : jdbc.queryForList("SELECT DISTINCT f.* FROM kb_framework f JOIN kb_control c ON c.framework_id = f.id WHERE c.policy_id = ? ORDER BY f.name", id))
                    n.frameworks.add(item(TYPES.get("framework"), f));
                n.canAck = true; n.canException = true; n.exceptionPolicy = id;
            }
            case "control" -> {
                Map<String, Object> p = row("kb_policy", num(r, "policy_id"));
                Map<String, Object> d = row("kb_domain", num(p, "domain_id"));
                crumbDomain(n, d);
                n.crumbs.add(new Crumb(str(p, "code"), "/policy/policy/" + id(p)));
                n.facts.add(new Fact("Policy", str(p, "title"), "/policy/policy/" + id(p)));
                n.facts.add(new Fact("Type", str(r, "control_type"), null));
                n.facts.add(new Fact("Frequency", str(r, "frequency"), null));
                n.facts.add(new Fact("Risk level", str(r, "risk_level"), null));
                if (r.get("framework_id") != null) {
                    Map<String, Object> f = row("kb_framework", num(r, "framework_id"));
                    n.facts.add(new Fact("Framework", str(f, "name"), "/policy/framework/" + id(f)));
                }
                n.summary = str(r, "description");
                n.sections.add(section("Procedures that carry out this control", TYPES.get("procedure"), "SELECT * FROM kb_procedure WHERE control_id = ? ORDER BY code", id));
                n.canException = true; n.exceptionPolicy = num(r, "policy_id"); n.exceptionControl = id;
            }
            case "procedure" -> {
                Map<String, Object> c = row("kb_control", num(r, "control_id"));
                Map<String, Object> p = row("kb_policy", num(c, "policy_id"));
                Map<String, Object> d = row("kb_domain", num(p, "domain_id"));
                crumbDomain(n, d);
                n.crumbs.add(new Crumb(str(p, "code"), "/policy/policy/" + id(p)));
                n.crumbs.add(new Crumb(str(c, "code"), "/policy/control/" + id(c)));
                n.facts.add(new Fact("Control", str(c, "title"), "/policy/control/" + id(c)));
                n.facts.add(new Fact("Policy", str(p, "title"), "/policy/policy/" + id(p)));
                n.facts.add(new Fact("Performed by", str(r, "role_owner"), null));
                n.facts.add(new Fact("Estimated time", str(r, "est_minutes") + " minutes", null));
                n.summary = "Performed by " + str(r, "role_owner") + ", about " + str(r, "est_minutes") + " minutes.";
                for (String s : str(r, "steps").split("(?<=\\.)\\s+(?=\\d+\\.)")) n.steps.add(s.replaceFirst("^\\d+\\.\\s*", ""));
            }
            case "article" -> {
                n.crumbs.add(new Crumb("Knowledge base", "/policy/knowledge"));
                n.facts.add(new Fact("Category", str(r, "category"), null));
                if (r.get("policy_id") != null) {
                    Map<String, Object> p = row("kb_policy", num(r, "policy_id"));
                    n.facts.add(new Fact("Policy", str(p, "title"), "/policy/policy/" + id(p)));
                }
                n.summary = null;
                n.body.add(str(r, "body"));
                n.canFeedback = true;
            }
            case "framework" -> {
                n.crumbs.add(new Crumb("Frameworks", "/policy/frameworks"));
                n.facts.add(new Fact("Issuer", str(r, "issuer"), null));
                n.summary = str(r, "description");
                n.sections.add(section("Controls mapped to this framework", TYPES.get("control"), "SELECT * FROM kb_control WHERE framework_id = ? ORDER BY code", id));
            }
            default -> throw new Missing();
        }
        n.crumbs.add(new Crumb(self.code, null));
        n.sections.removeIf(s -> s.items.isEmpty());
        n.related = xrefs(type, id, true);
        n.referencedBy = xrefs(type, id, false);
        m.addAttribute("n", n);
        m.addAttribute("done", done);
        common(m, n.title, switch (type) { case "policy" -> "policies"; case "control" -> "controls"; case "article" -> "knowledge"; case "procedure" -> "procedures"; default -> type + "s"; });
        return "policyhub/node";
    }

    // ------------------------------------------------------------------ actions (no sign-in)

    @GetMapping("/policy/{id:\\d+}/acknowledge")
    public String ackForm(@PathVariable long id, Model m) {
        Map<String, Object> p = row("kb_policy", id);
        if (p == null) throw new Missing();
        common(m, "Acknowledge policy", "policies");
        m.addAttribute("p", item(TYPES.get("policy"), p));
        m.addAttribute("error", null);
        return "policyhub/acknowledge";
    }

    @PostMapping("/policy/{id:\\d+}/acknowledge")
    public String ackSave(@PathVariable long id, @RequestParam String name, @RequestParam(required = false) String comment,
                          @RequestParam(required = false) String confirm, Model m, RedirectAttributes ra) {
        Map<String, Object> p = row("kb_policy", id);
        if (p == null) throw new Missing();
        if (name == null || name.isBlank() || confirm == null) {
            common(m, "Acknowledge policy", "policies");
            m.addAttribute("p", item(TYPES.get("policy"), p));
            m.addAttribute("error", "Please enter your name and tick the confirmation box.");
            return "policyhub/acknowledge";
        }
        jdbc.update("INSERT INTO kb_ack (username, created_at, status, policy_id, comment_text) VALUES (?, ?, 'ACKNOWLEDGED', ?, ?)",
                clip(name, 100), Timestamp.valueOf(LocalDateTime.now()), id, clip(comment, 300));
        return "redirect:/policy/policy/" + id + "?done=ack";
    }

    @GetMapping("/exception/new")
    public String exceptionForm(@RequestParam(required = false) Long policy, @RequestParam(required = false) Long control, Model m) {
        common(m, "Request an exception", "");
        exceptionModel(m, policy, control, null);
        return "policyhub/exception";
    }

    @PostMapping("/exception/new")
    public String exceptionSave(@RequestParam String name, @RequestParam Long policy, @RequestParam(required = false) Long control,
                                @RequestParam String title, @RequestParam String justification, @RequestParam String expires, Model m) {
        String error = null;
        LocalDate until = null;
        try { until = LocalDate.parse(expires); } catch (RuntimeException e) { error = "Please choose a date the exception is needed until."; }
        if (error == null && !until.isAfter(LocalDate.now())) error = "Please choose an end date in the future.";
        if (error == null && (name.isBlank() || title.isBlank() || justification.isBlank())) error = "Please complete every field.";
        if (error == null && row("kb_policy", policy) == null) error = "Please choose a policy.";
        if (error != null) {
            common(m, "Request an exception", "");
            exceptionModel(m, policy, control, error);
            m.addAttribute("form", Map.of("name", name, "title", title, "justification", justification, "expires", expires));
            return "policyhub/exception";
        }
        String ref = "EXC-" + LocalDate.now().getYear() + "-" + String.format("%06d", (int) (Math.random() * 1_000_000));
        jdbc.update("INSERT INTO kb_exception (username, created_at, status, ref_no, policy_id, control_id, title, justification, expires_on) VALUES (?, ?, 'SUBMITTED', ?, ?, ?, ?, ?, ?)",
                clip(name, 100), Timestamp.valueOf(LocalDateTime.now()), ref, policy, control, clip(title, 140), clip(justification, 600), Date.valueOf(until));
        return "redirect:/policy/exception/" + ref + "?new";
    }

    @GetMapping("/exception/{ref:EXC-[0-9A-Za-z-]+}")
    public String exceptionStatus(@PathVariable String ref, Model m, jakarta.servlet.http.HttpServletRequest req) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM kb_exception WHERE ref_no = ?", ref);
        if (rows.isEmpty()) throw new Missing();
        Map<String, Object> r = rows.get(0);
        common(m, "Exception " + ref, "");
        m.addAttribute("x", r);
        m.addAttribute("statusLabel", pretty(str(r, "status")));
        m.addAttribute("policy", item(TYPES.get("policy"), row("kb_policy", num(r, "policy_id"))));
        m.addAttribute("control", r.get("control_id") == null ? null : item(TYPES.get("control"), row("kb_control", num(r, "control_id"))));
        m.addAttribute("expires", day(r.get("expires_on")));
        m.addAttribute("submitted", req.getParameter("new") != null);
        return "policyhub/exception-status";
    }

    @GetMapping("/exception/track")
    public String track(@RequestParam(required = false) String ref, Model m) {
        if (ref != null && !ref.isBlank()) {
            String r = ref.trim().toUpperCase(Locale.ROOT);
            if (!jdbc.queryForList("SELECT 1 FROM kb_exception WHERE ref_no = ?", r).isEmpty()) return "redirect:/policy/exception/" + r;
            m.addAttribute("error", "We could not find an exception request with that reference.");
        }
        common(m, "Track an exception request", "");
        return "policyhub/track";
    }

    @PostMapping("/article/{id:\\d+}/feedback")
    public String feedback(@PathVariable long id, @RequestParam String rating, @RequestParam(required = false) String comment) {
        if (row("kb_article", id) == null) throw new Missing();
        String r = List.of("Helpful", "Partly helpful", "Not helpful").contains(rating) ? rating : "Helpful";
        jdbc.update("INSERT INTO kb_feedback (username, created_at, article_id, rating, comment_text) VALUES ('guest', ?, ?, ?, ?)",
                Timestamp.valueOf(LocalDateTime.now()), id, r, clip(comment, 300));
        return "redirect:/policy/article/" + id + "?done=fb";
    }

    // ------------------------------------------------------------------ helpers: queries

    private void exceptionModel(Model m, Long policy, Long control, String error) {
        List<Item> policies = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList("SELECT * FROM kb_policy ORDER BY code")) policies.add(item(TYPES.get("policy"), r));
        List<Item> controls = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList("SELECT * FROM kb_control ORDER BY code")) controls.add(item(TYPES.get("control"), r));
        m.addAttribute("policies", policies);
        m.addAttribute("controls", controls);
        m.addAttribute("selPolicy", policy);
        m.addAttribute("selControl", control);
        m.addAttribute("error", error);
        m.addAttribute("minDate", LocalDate.now().plusDays(1).toString());
        if (!m.containsAttribute("form")) m.addAttribute("form", Map.of("name", "", "title", "", "justification", "", "expires", ""));
    }

    private List<Item> query(T t, Map<String, String> p) {
        StringBuilder sql = new StringBuilder("SELECT * FROM " + t.table + " x");
        List<String> where = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        String lens = p.get("lens");
        if (lens != null && !lens.isBlank()) {
            if (t.tagCol == null) return List.of();
            where.add("x.id IN (SELECT g." + t.tagCol + " FROM kb_tag g JOIN kb_lens l ON l.id = g.lens_id WHERE l.code = ? AND g." + t.tagCol + " IS NOT NULL)");
            args.add(lens);
        }
        Map<String, String> fm = FILTERS.getOrDefault(t.key, Map.of());
        for (Map.Entry<String, String> e : fm.entrySet()) {
            String v = p.get(e.getKey());
            if (v == null || v.isBlank()) continue;
            where.add("x." + e.getValue() + " = ?");
            if (e.getValue().endsWith("_id")) {
                try { args.add(Long.parseLong(v)); } catch (NumberFormatException ex) { return List.of(); }
            } else args.add(v);
        }
        String q = p.get("q");
        if (q != null && !q.isBlank()) {
            List<String> ors = new ArrayList<>();
            for (String c : t.search) { ors.add("LOWER(x." + c + ") LIKE ?"); args.add("%" + q.trim().toLowerCase(Locale.ROOT) + "%"); }
            where.add("(" + String.join(" OR ", ors) + ")");
        }
        if (!where.isEmpty()) sql.append(" WHERE ").append(String.join(" AND ", where));
        sql.append(" ORDER BY x.code");
        List<Item> out = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList(sql.toString(), args.toArray())) {
            if (out.size() >= 200) break;
            out.add(item(t, r));
        }
        return out;
    }

    private Section section(String heading, T t, String sql, long id) {
        Section s = new Section();
        s.heading = heading;
        for (Map<String, Object> r : jdbc.queryForList(sql, id)) s.items.add(item(t, r));
        return s;
    }

    private List<Item> byCodes(String type, String... codes) {
        T t = TYPES.get(type);
        List<Item> out = new ArrayList<>();
        for (String c : codes) {
            List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM " + t.table + " WHERE code = ?", c);
            if (!rows.isEmpty()) out.add(item(t, rows.get(0)));
        }
        return out;
    }

    private static final String[] SRC = { "policy_id", "control_id", "procedure_id", "article_id" };
    private static final String[] SRC_TYPE = { "policy", "control", "procedure", "article" };
    private static final String[] DST = { "t_domain_id", "t_policy_id", "t_control_id", "t_procedure_id", "t_article_id", "t_framework_id" };
    private static final String[] DST_TYPE = { "domain", "policy", "control", "procedure", "article", "framework" };

    private List<Rel> xrefs(String type, long id, boolean outgoing) {
        List<Rel> out = new ArrayList<>();
        String col = null;
        String[] cols = outgoing ? SRC : DST, types = outgoing ? SRC_TYPE : DST_TYPE;
        for (int i = 0; i < cols.length; i++) if (types[i].equals(type)) col = cols[i];
        if (col == null) return out;
        String[] otherCols = outgoing ? DST : SRC, otherTypes = outgoing ? DST_TYPE : SRC_TYPE;
        for (Map<String, Object> x : jdbc.queryForList("SELECT * FROM kb_xref WHERE " + col + " = ? ORDER BY id", id)) {
            for (int i = 0; i < otherCols.length; i++) {
                Object v = x.get(otherCols[i]);
                if (v == null) continue;
                T t = TYPES.get(otherTypes[i]);
                Map<String, Object> r = row(t.table, ((Number) v).longValue());
                if (r == null) continue;
                Rel rel = new Rel();
                rel.relation = outgoing ? str(x, "relation") : reverse(str(x, "relation"));
                rel.item = item(t, r);
                out.add(rel);
            }
        }
        return out;
    }

    private static String reverse(String relation) {
        return switch (relation) {
            case "Depends on" -> "Required by";
            case "Implements" -> "Implemented by";
            case "Evidence for" -> "Evidenced by";
            case "Supersedes" -> "Superseded by";
            case "Escalates to" -> "Escalated from";
            default -> relation;
        };
    }

    private Map<String, Object> row(String table, long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM " + table + " WHERE id = ?", id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    private List<Lens> lensesWithCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Map<String, Object> r : jdbc.queryForList("SELECT l.code AS code, COUNT(*) AS n FROM kb_tag g JOIN kb_lens l ON l.id = g.lens_id GROUP BY l.code"))
            counts.put(str(r, "code"), ((Number) r.get("n")).longValue());
        for (Lens l : LENSES) l.nodes = counts.getOrDefault(l.code, 0L).intValue();
        return LENSES;
    }

    private static Lens lensByCode(String code) {
        for (Lens l : LENSES) if (l.code.equalsIgnoreCase(code)) return l;
        return null;
    }

    private static Lens lensByName(String name) {
        for (Lens l : LENSES) if (l.name.equalsIgnoreCase(name.trim())) return l;
        return null;
    }

    // ------------------------------------------------------------------ helpers: view building

    private Item item(T t, Map<String, Object> r) {
        Item i = new Item();
        i.type = t.key; i.typeLabel = t.singular; i.id = num(r, "id"); i.code = str(r, "code"); i.title = str(r, t.label);
        i.path = "/policy/" + t.key + "/" + i.id;
        i.icon = ICON_DEFAULT;
        switch (t.key) {
            case "domain" -> { i.icon = ICONS.getOrDefault(i.code, ICON_DEFAULT); i.summary = clip(str(r, "summary"), 170); i.meta = str(r, "owner"); }
            case "policy" -> { i.summary = clip(str(r, "summary"), 170); i.badge = str(r, "lifecycle"); i.badgeClass = "pub".equals(slug(i.badge)) || "published".equals(slug(i.badge)) ? "ok" : "warn"; i.meta = "Version " + str(r, "version") + " \u00b7 " + str(r, "owner"); }
            case "control" -> { i.summary = clip(str(r, "description"), 170); i.badge = str(r, "risk_level") + " risk"; i.badgeClass = "High".equals(str(r, "risk_level")) ? "high" : "Medium".equals(str(r, "risk_level")) ? "med" : "low"; i.meta = str(r, "control_type") + " \u00b7 " + str(r, "frequency"); }
            case "procedure" -> { i.summary = "Performed by " + str(r, "role_owner") + ", about " + str(r, "est_minutes") + " minutes."; i.meta = str(r, "role_owner"); }
            case "article" -> { i.summary = clip(str(r, "body"), 170); i.badge = str(r, "category"); i.badgeClass = "info"; }
            case "framework" -> { i.summary = clip(str(r, "description"), 170); i.meta = str(r, "issuer"); }
            default -> { }
        }
        String lenses = r.containsKey("lenses") ? str(r, "lenses") : "";
        if (!lenses.isBlank()) for (String name : lenses.split(",")) { Lens l = lensByName(name); if (l != null) i.lenses.add(l); }
        return i;
    }

    private void crumbDomain(Node n, Map<String, Object> d) {
        n.crumbs.add(new Crumb(str(d, "name"), "/policy/domain/" + id(d)));
    }

    private static String heading(T t) {
        return switch (t.key) {
            case "domain" -> "Browse by domain";
            case "policy" -> "Policies";
            case "control" -> "Controls";
            case "procedure" -> "Procedures";
            case "article" -> "Knowledge base";
            default -> "Frameworks and standards";
        };
    }

    private static String intro(T t) {
        return switch (t.key) {
            case "domain" -> "Eight domains, each with its own policies, controls and procedures.";
            case "policy" -> "The rules that apply to everyone, with the controls and guidance behind each one.";
            case "control" -> "How each policy is enforced, tested and evidenced.";
            case "procedure" -> "Step-by-step instructions for carrying out a control.";
            case "article" -> "Guidance, FAQs, how-tos, templates and case studies.";
            default -> "Standards and regulations that the controls map to.";
        };
    }

    private List<Facet> facets(T t, String path, Map<String, String> params) {
        List<Facet> out = new ArrayList<>();
        Map<String, String> p = new LinkedHashMap<>();
        for (String k : List.of("lens", "domain", "status", "type", "risk", "framework", "category", "policy", "control"))
            if (params.get(k) != null && !params.get(k).isBlank()) p.put(k, params.get(k));
        switch (t.key) {
            case "policy" -> {
                out.add(facet("Domain", path, p, "domain", jdbc.queryForList("SELECT id, name FROM kb_domain ORDER BY name"), "id", "name"));
                out.add(facetValues("Lifecycle", path, p, "status", List.of("Published", "Under review", "Draft", "Retired")));
            }
            case "control" -> {
                out.add(facetValues("Type", path, p, "type", List.of("Preventive", "Detective", "Corrective")));
                out.add(facetValues("Risk", path, p, "risk", List.of("High", "Medium", "Low")));
                out.add(facet("Framework", path, p, "framework", jdbc.queryForList("SELECT id, name FROM kb_framework ORDER BY name"), "id", "name"));
            }
            case "article" -> out.add(facetValues("Category", path, p, "category", List.of("Guidance", "FAQ", "How-to", "Template", "Case study")));
            default -> { }
        }
        if (t.tagCol != null) out.add(lensFacet(path, p));
        return out;
    }

    private Facet lensFacet(String path, Map<String, String> p) {
        Facet f = new Facet();
        f.title = "Industry lens";
        String cur = p.get("lens");
        f.opts.add(opt("All", path, p, "lens", null, cur == null || cur.isBlank()));
        for (Lens l : LENSES) f.opts.add(opt(l.name, path, p, "lens", l.code, l.code.equalsIgnoreCase(cur)));
        return f;
    }

    private Facet facet(String title, String path, Map<String, String> p, String key, List<Map<String, Object>> rows, String idCol, String labelCol) {
        Facet f = new Facet();
        f.title = title;
        String cur = p.get(key);
        f.opts.add(opt("All", path, p, key, null, cur == null));
        for (Map<String, Object> r : rows) f.opts.add(opt(str(r, labelCol), path, p, key, str(r, idCol), str(r, idCol).equals(cur)));
        return f;
    }

    private Facet facetValues(String title, String path, Map<String, String> p, String key, List<String> values) {
        Facet f = new Facet();
        f.title = title;
        String cur = p.get(key);
        f.opts.add(opt("All", path, p, key, null, cur == null));
        for (String v : values) f.opts.add(opt(v, path, p, key, v, v.equals(cur)));
        return f;
    }

    private static Opt opt(String label, String path, Map<String, String> current, String key, String value, boolean active) {
        UriComponentsBuilder b = UriComponentsBuilder.fromPath(path);
        for (Map.Entry<String, String> e : current.entrySet()) if (!e.getKey().equals(key)) b.queryParam(e.getKey(), e.getValue());
        if (value != null) b.queryParam(key, value);
        Opt o = new Opt();
        o.label = label; o.active = active; o.href = b.build().encode().toUriString();
        return o;
    }

    private static String str(Map<String, Object> r, String col) {
        if (r == null) return "";
        Object v = r.get(col);
        return v == null ? "" : v.toString();
    }

    private static long num(Map<String, Object> r, String col) { return ((Number) r.get(col)).longValue(); }

    private static long id(Map<String, Object> r) { return num(r, "id"); }

    private static String clip(String s, int n) {
        if (s == null) return null;
        String t = s.trim();
        return t.length() <= n ? t : t.substring(0, n - 1).trim() + "\u2026";
    }

    private static String day(Object v) {
        if (v == null) return "";
        if (v instanceof Date d) return d.toLocalDate().format(DAY);
        if (v instanceof java.util.Date d) return new Date(d.getTime()).toLocalDate().format(DAY);
        return v.toString();
    }

    private static String slug(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z]+", "-"); }

    private static String pretty(String s) {
        String t = s.replace('_', ' ').toLowerCase(Locale.ROOT);
        return t.isEmpty() ? t : Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }
}
