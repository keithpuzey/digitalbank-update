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

    private final VerticalRegistry registry;
    private final VerticalSettings settings;
    private final EntityStore store;
    private final EntityService service;
    private final BasketService basket;

    public PlatformApiController(VerticalRegistry registry, VerticalSettings settings, EntityStore store, EntityService service, BasketService basket) {
        this.registry = registry; this.settings = settings; this.store = store; this.service = service; this.basket = basket;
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

    @Operation(summary = "Create an item (JSON object of field values)")
    @PostMapping("/{vk}/{ek}")
    public ResponseEntity<Map<String, Object>> create(@PathVariable String vk, @PathVariable String ek, @RequestBody Map<String, Object> body, Authentication auth) {
        VerticalDef v = vertical(vk);
        EntityDef e = entity(v, ek, auth);
        long id = service.create(vk, ek, body, auth.getName(), PlatformSecurity.isAdmin(auth));
        Map<String, Object> rec = store.find(e, id);
        store.decorate(v, e, rec);
        return ResponseEntity.status(HttpStatus.CREATED).body(lower(rec));
    }

    @Operation(summary = "Run a workflow action such as cancel, pay or approve")
    @PostMapping("/{vk}/{ek}/{id}/actions/{action}")
    public Map<String, Object> action(@PathVariable String vk, @PathVariable String ek, @PathVariable long id, @PathVariable String action, Authentication auth) {
        VerticalDef v = vertical(vk);
        EntityDef e = entity(v, ek, auth);
        service.action(vk, ek, id, action, auth.getName(), PlatformSecurity.isAdmin(auth));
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
