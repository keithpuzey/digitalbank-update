package io.digisic.bank.platform;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * REST API for every vertical, generated from the same definitions as the web UI:
 * list/search, read, create, run workflow actions and (retail-style) checkout.
 * Authenticate with the usual JWT from /api/v1/auth.
 */
@RestController
@RequestMapping("/api/v1/verticals")
@Tag(name = "Verticals", description = "Retail, travel, grocery, health, insurance, telecom, logistics, public sector, utilities, manufacturing, streaming and real estate demo APIs")
public class PlatformApiController {

    @org.springframework.beans.factory.annotation.Autowired private DemoFlags demoFlags;
    private final VerticalRegistry registry;
    private final VerticalSettings settings;
    private final EntityStore store;
    private final EntityService service;
    private final BasketService basket;
    private final VFmt fmt;

    public PlatformApiController(VerticalRegistry registry, VerticalSettings settings, EntityStore store, EntityService service, BasketService basket, VFmt fmt) {
        this.fmt = fmt; this.registry = registry; this.settings = settings; this.store = store; this.service = service; this.basket = basket;
    }

    @Operation(summary = "The demos on offer, with their branding (no sign-in needed; used by the demo launcher before login)")
    @GetMapping("/public")
    public List<Map<String, Object>> publicList() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (VerticalDef v : registry.all()) {
            if (v.builtIn || !settings.isEnabled(v.key)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", v.key); m.put("name", v.name); m.put("industry", v.industry); m.put("enabled", true);
            m.put("icon", v.icon); m.put("color", v.color); m.put("color2", v.color2); m.put("tagline", v.tagline);
            m.put("intro", v.intro); m.put("highlights", v.highlights);
            m.put("skin", v.skin); m.put("nav", v.nav);
            out.add(m);
        }
        return out;
    }

    @Operation(summary = "List the verticals and the item types each one offers")
    @GetMapping
    public List<Map<String, Object>> verticals() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (VerticalDef v : registry.all()) {
            if (v.builtIn) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", v.key); m.put("name", v.name); m.put("industry", v.industry); m.put("enabled", settings.isEnabled(v.key));
            List<String> es = new ArrayList<>();
            for (EntityDef e : v.menuEntities()) es.add(e.key);
            m.put("entities", es);
            m.put("basket", v.hasBasket());
            m.put("icon", v.icon); m.put("color", v.color); m.put("color2", v.color2); m.put("tagline", v.tagline);
            out.add(m);
        }
        return out;
    }

    @Operation(summary = "Search and page through the items of a type (your own records, or everything for admins)")
    @GetMapping("/{vk}/{ek}")
    public Map<String, Object> list(@PathVariable String vk, @PathVariable String ek, Authentication auth,
                                    @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size, @RequestParam Map<String, String> all) {
        VerticalDef v = vertical(vk);
        EntityDef e = entity(v, ek, auth);
        EntityStore.Query query = new EntityStore.Query();
        query.search = q;
        query.page = Math.max(0, page);
        query.size = Math.max(1, Math.min(size, 100));
        if (e.isRecord() && !PlatformSecurity.isAdmin(auth)) query.owner = auth.getName();
        for (Map.Entry<String, String> en : all.entrySet()) if (en.getKey().startsWith("filter.")) query.filters.put(en.getKey().substring(7), en.getValue());
        EntityStore.Page p = store.list(v, e, query);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", lower(p.rows)); out.put("total", p.total); out.put("page", p.page); out.put("size", p.size); out.put("pages", p.getPages());
        return out;
    }

    @Operation(summary = "Describe a vertical: item types, fields, workflow actions and basket settings (used by the desktop demo client)")
    @GetMapping("/{vk}/meta")
    public Map<String, Object> meta(@PathVariable String vk, Authentication auth, @RequestParam(required = false) String role) {
        VerticalDef v = vertical(vk);
        boolean admin = PlatformSecurity.isAdmin(auth);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", v.key); m.put("name", v.name); m.put("industry", v.industry); m.put("icon", v.icon);
        m.put("color", v.color); m.put("color2", v.color2); m.put("tagline", v.tagline); m.put("intro", v.intro);
        m.put("highlights", v.highlights); m.put("admin", admin);
        m.put("nav", v.nav); m.put("skin", v.skin); m.put("homeKind", v.homeKind);
        String er = role != null && v.roles.containsKey(role) ? role : null;   // entity scope only when a role is asked for
        String rk = er != null ? er : v.defaultRole;
        List<Map<String, Object>> rl = new ArrayList<>();
        for (VerticalDef.Role r : v.roles.values()) { Map<String, Object> y = new LinkedHashMap<>(); y.put("key", r.key); y.put("label", r.label); y.put("icon", r.icon); y.put("tagline", r.tagline); rl.add(y); }
        m.put("roles", rl); m.put("role", rk);
        List<String> sf = new ArrayList<>();
        for (String f : demoFlags.active(auth.getName())) if (f.startsWith(vk + "/")) sf.add(f.substring(vk.length() + 1));
        m.put("scenarioFlags", sf);
        List<String> uf = new ArrayList<>();
        for (String f : demoFlags.active(auth.getName())) if (f.startsWith(DemoFlags.UI_KEY + "/")) uf.add(f.substring(DemoFlags.UI_KEY.length() + 1));
        m.put("uiFlags", uf);   // look-and-accessibility flags (high-contrast, large-text, dark-mode, ...) so the native apps can follow them   // scenario flags this user has on for this demo, so an app can show a banner
        List<Map<String, Object>> ks = new ArrayList<>();
        for (VerticalDef.Kpi k : v.kpis) {
            if (k.role != null && !k.role.equals(rk)) continue;
            Number n = 0;
            try { n = k.perUser ? store.jdbc().queryForObject(k.sql, Number.class, auth.getName()) : store.jdbc().queryForObject(k.sql, Number.class); } catch (Exception ignored) { /* a KPI must never break the page */ }
            Map<String, Object> y = new LinkedHashMap<>();
            y.put("label", k.label); y.put("icon", k.icon); y.put("value", fmt.kpi(k, n == null ? java.math.BigDecimal.ZERO : n));
            ks.add(y);
        }
        m.put("kpis", ks);
        if (v.hasBasket()) {
            Map<String, Object> b = new LinkedHashMap<>();
            b.put("catalogEntity", v.basket.catalogEntity); b.put("orderEntity", v.basket.orderEntity); b.put("lineEntity", v.basket.lineEntity);
            b.put("priceColumn", v.basket.priceColumn); b.put("stockColumn", v.basket.stockColumn); b.put("nameColumn", v.basket.nameColumn);
            b.put("itemNoun", v.basket.itemNoun); b.put("extraColumns", v.basket.extraColumns);
            m.put("basket", b);
        } else m.put("basket", null);
        List<Map<String, Object>> es = new ArrayList<>();
        for (EntityDef e : er == null ? v.menuEntities() : v.menuEntities(er)) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("key", e.key); x.put("label", e.label); x.put("plural", e.plural); x.put("icon", e.icon);
            x.put("kind", e.kind.name()); x.put("intro", e.intro); x.put("view", e.view); x.put("grid", e.grid);
            x.put("titleField", e.titleField); x.put("subtitleField", e.subtitleField); x.put("badgeField", e.badgeField); x.put("priceField", e.priceField);
            x.put("statuses", e.statuses); x.put("createLabel", e.createLabel);
            x.put("canCreate", e.canCreate(admin, er));
            List<Map<String, Object>> cols = new ArrayList<>();
            for (EntityDef.Field f : e.listFieldsFor(admin)) cols.add(fieldMeta(f));
            x.put("listColumns", cols);
            List<Map<String, Object>> fs = new ArrayList<>();
            for (EntityDef.Field f : e.fields.values()) fs.add(fieldMeta(f));
            x.put("fields", fs);
            List<Map<String, Object>> as = new ArrayList<>();
            for (EntityDef.Action a : e.actions) {
                if (a.adminOnly && !admin) continue;
                Map<String, Object> y = new LinkedHashMap<>();
                y.put("key", a.key); y.put("label", a.label); y.put("style", a.style); y.put("from", a.from); y.put("to", a.to); y.put("confirm", a.confirm);
                as.add(y);
            }
            x.put("actions", as);
            List<Map<String, Object>> cs = new ArrayList<>();
            for (EntityDef.Cta c : e.ctasFor(er)) {
                Map<String, Object> y = new LinkedHashMap<>();
                y.put("label", c.label); y.put("targetEntity", c.targetEntity); y.put("refColumn", c.refColumn);
                cs.add(y);
            }
            x.put("ctas", cs);
            es.add(x);
        }
        m.put("entities", es);
        return m;
    }

    private Map<String, Object> fieldMeta(EntityDef.Field f) {
        Map<String, Object> y = new LinkedHashMap<>();
        y.put("column", f.column); y.put("label", f.label); y.put("type", f.type.name()); y.put("required", f.required); y.put("system", f.system);
        y.put("help", f.help); y.put("default", f.def); y.put("profile", f.profile); y.put("maxLen", f.maxLen); y.put("min", f.min); y.put("max", f.max);
        y.put("options", f.options); y.put("refEntity", f.refEntity);
        return y;
    }

    @Operation(summary = "Choices for a reference field (id and label), for the signed-in user")
    @GetMapping("/{vk}/{ek}/options/{field}")
    public List<Map<String, Object>> options(@PathVariable String vk, @PathVariable String ek, @PathVariable String field, Authentication auth) {
        VerticalDef v = vertical(vk);
        EntityDef e = entity(v, ek, auth);
        EntityDef.Field f = e.field(field);
        if (f == null || !f.isRef()) throw new PlatformException("Unknown reference field '" + field + "'.", 404);
        List<Map<String, Object>> out = new ArrayList<>();
        for (EntityStore.Option o : store.options(v, f, auth.getName(), PlatformSecurity.isAdmin(auth))) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.id); m.put("label", o.label);
            out.add(m);
        }
        return out;
    }

    @Operation(summary = "Read one item")
    @GetMapping("/{vk}/{ek}/{id}")
    public Map<String, Object> get(@PathVariable String vk, @PathVariable String ek, @PathVariable long id, Authentication auth) {
        VerticalDef v = vertical(vk);
        EntityDef e = entity(v, ek, auth);
        Map<String, Object> rec = store.find(e, id);
        if (rec == null || (e.isRecord() && !PlatformSecurity.isAdmin(auth) && !auth.getName().equals(rec.get("username"))))
            throw new PlatformException(e.label + " not found.", 404);
        store.decorate(v, e, rec);
        return lower(rec);
    }

    @Operation(summary = "Create an item (JSON object of field values). Add ?role=patient where a demo has scenarios (health: patient, doctor, pharmacist).")
    @PostMapping("/{vk}/{ek}")
    public ResponseEntity<Map<String, Object>> create(@PathVariable String vk, @PathVariable String ek, @RequestBody Map<String, Object> body, Authentication auth,
                                                      @RequestParam(required = false) String role) {
        VerticalDef v = vertical(vk);
        EntityDef e = entity(v, ek, auth);
        long id = service.create(vk, ek, body, auth.getName(), PlatformSecurity.isAdmin(auth), role);
        Map<String, Object> rec = store.find(e, id);
        store.decorate(v, e, rec);
        return ResponseEntity.status(HttpStatus.CREATED).body(lower(rec));
    }

    @Operation(summary = "Run a workflow action such as cancel, pay or approve")
    @PostMapping("/{vk}/{ek}/{id}/actions/{action}")
    public Map<String, Object> action(@PathVariable String vk, @PathVariable String ek, @PathVariable long id, @PathVariable String action, Authentication auth,
                                      @RequestParam(required = false) String role) {
        VerticalDef v = vertical(vk);
        EntityDef e = entity(v, ek, auth);
        service.action(vk, ek, id, action, auth.getName(), PlatformSecurity.isAdmin(auth), role);
        Map<String, Object> rec = store.find(e, id);
        store.decorate(v, e, rec);
        return lower(rec);
    }

    @Operation(summary = "Checkout: body {items:[{productId, qty}], plus the order fields such as ship_name}")
    @PostMapping("/{vk}/checkout")
    public ResponseEntity<Map<String, Object>> checkout(@PathVariable String vk, @RequestBody Map<String, Object> body, Authentication auth) {
        VerticalDef v = vertical(vk);
        if (!v.hasBasket()) throw new PlatformException("This vertical has no basket.", 404);
        Map<Long, Integer> cart = new LinkedHashMap<>();
        Object items = body.get("items");
        if (items instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof Map<?, ?> m && m.get("productId") != null)
                    cart.merge(Long.valueOf(m.get("productId").toString()), m.get("qty") == null ? 1 : Integer.valueOf(m.get("qty").toString()), Integer::sum);
            }
        }
        Map<String, String> params = new LinkedHashMap<>();
        for (Map.Entry<String, Object> en : body.entrySet()) if (!"items".equals(en.getKey()) && en.getValue() != null) params.put(en.getKey(), en.getValue().toString());
        long id = basket.checkoutCart(vk, cart, params, auth.getName(), PlatformSecurity.isAdmin(auth));
        EntityDef orderE = v.entity(v.basket.orderEntity);
        Map<String, Object> rec = store.find(orderE, id);
        store.decorate(v, orderE, rec);
        return ResponseEntity.status(HttpStatus.CREATED).body(lower(rec));
    }

    @ExceptionHandler(PlatformException.class)
    public ResponseEntity<Map<String, Object>> handle(PlatformException ex) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", ex.getStatus());
        m.put("error", HttpStatus.valueOf(ex.getStatus()).getReasonPhrase());
        m.put("message", ex.getMessage());
        return ResponseEntity.status(ex.getStatus()).body(m);
    }

    private VerticalDef vertical(String vk) {
        VerticalDef v = registry.get(vk);
        if (v == null || v.builtIn) throw new PlatformException("Unknown vertical '" + vk + "'.", 404);
        if (!settings.isEnabled(vk)) throw new PlatformException("The '" + vk + "' demo is currently disabled.", 503);
        return v;
    }

    private EntityDef entity(VerticalDef v, String ek, Authentication auth) {
        EntityDef e = v.entity(ek);
        if (e == null) throw new PlatformException("Unknown item type '" + ek + "'.", 404);
        if (e.hidden && !PlatformSecurity.isAdmin(auth)) throw new PlatformException("Unknown item type '" + ek + "'.", 404);
        return e;
    }

    /** Column names come back in the database's own case (upper on H2, lower on Postgres); the API always uses lower case. */
    private static Map<String, Object> lower(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> en : row.entrySet()) out.put(en.getKey().toLowerCase(java.util.Locale.ROOT), en.getValue());
        return out;
    }

    private static List<Map<String, Object>> lower(List<Map<String, Object>> rows) {
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        for (Map<String, Object> r : rows) out.add(lower(r));
        return out;
    }
}
