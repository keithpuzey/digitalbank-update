package io.digisic.bank.controller.web;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.digisic.bank.platform.*;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * One set of screens for every demo vertical, driven by the vertical definitions:
 * home dashboard, search/list, detail with workflow actions, create/edit forms, basket and checkout.
 */
@Controller
@RequestMapping("/v")
public class WebVerticalController extends WebCommonController {

    @Autowired private VerticalRegistry registry;
    @Autowired private VerticalSettings settings;
    @Autowired private EntityStore store;
    @Autowired private EntityService service;
    @Autowired private BasketService basket;
    @Autowired private DemoDataService demo;

    // ------------------------------------------------------------------ home

    @GetMapping("/{vk}")
    public String home(@PathVariable String vk, Principal principal, Authentication auth, HttpSession session, Model model) {
        VerticalDef v = prepare(vk, principal, auth, session, model);
        boolean admin = PlatformSecurity.isAdmin(auth);
        List<Map<String, Object>> kpis = new ArrayList<>();
        for (VerticalDef.Kpi k : v.kpis) {
            Number n = 0;
            try {
                n = k.perUser ? store.jdbc().queryForObject(k.sql, Number.class, principal.getName()) : store.jdbc().queryForObject(k.sql, Number.class);
            } catch (Exception ignored) { /* a KPI must never break the page */ }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("kpi", k);
            m.put("value", n == null ? BigDecimal.ZERO : n);
            kpis.add(m);
        }
        List<Map<String, Object>> mine = new ArrayList<>();
        for (EntityDef e : v.records()) {
            List<Map<String, Object>> rows = store.recent(v, e, principal.getName(), 5);
            if (rows.isEmpty()) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("entity", e);
            m.put("rows", rows);
            mine.add(m);
        }
        model.addAttribute("kpis", kpis);
        model.addAttribute("mine", mine);
        model.addAttribute("hasData", !mine.isEmpty());
        model.addAttribute("pageTitle", v.name);
        return "vertical/home";
    }

    @PostMapping("/{vk}/sample-data")
    public String sampleData(@PathVariable String vk, Principal principal, RedirectAttributes flash) {
        requireDemoVertical(vk);
        demo.sampleDataFor(vk, principal.getName());
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Sample data created for you.");
        return "redirect:/v/" + vk;
    }

    @PostMapping("/{vk}/clear-data")
    public String clearData(@PathVariable String vk, Principal principal, RedirectAttributes flash) {
        requireDemoVertical(vk);
        demo.clearUserData(vk, principal.getName());
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Your data in this demo has been removed.");
        return "redirect:/v/" + vk;
    }

    @GetMapping("/{vk}/lookup")
    public String lookup(@PathVariable String vk, @RequestParam String q, Principal principal, Authentication auth, RedirectAttributes flash) {
        VerticalDef v = requireDemoVertical(vk);
        if (v.lookup == null) return "redirect:/v/" + vk;
        EntityDef e = v.entity(v.lookup.entity);
        List<Map<String, Object>> rows = store.jdbc().queryForList("SELECT id, username FROM " + e.table + " WHERE UPPER(" + v.lookup.column + ") = ?", q.trim().toUpperCase());
        for (Map<String, Object> r : rows) {
            if (PlatformSecurity.isAdmin(auth) || principal.getName().equals(r.get("username")))
                return "redirect:/v/" + vk + "/" + e.key + "/" + r.get("id");
        }
        flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, "Nothing found for '" + q.trim() + "'.");
        return "redirect:/v/" + vk;
    }

    // ------------------------------------------------------------------ list

    @GetMapping("/{vk}/{ek}")
    public String list(@PathVariable String vk, @PathVariable String ek, Principal principal, Authentication auth, HttpSession session, Model model,
                       @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "false") boolean mine, @RequestParam Map<String, String> all) {
        VerticalDef v = prepare(vk, principal, auth, session, model);
        boolean admin = PlatformSecurity.isAdmin(auth);
        EntityDef e = entity(v, ek, admin);
        EntityStore.Query query = new EntityStore.Query();
        query.search = q;
        query.page = page;
        query.size = e.grid ? 12 : 15;
        if (e.isRecord() && (!admin || mine)) query.owner = principal.getName();
        Map<String, String> selected = new LinkedHashMap<>();
        for (EntityDef.Field f : e.facetFields()) {
            String val = all.get("f_" + f.column);
            if (val != null && !val.isBlank()) { query.filters.put(f.column, val); selected.put(f.column, val); }
        }
        String status = all.get("f_status");
        if (e.hasStatus() && status != null && !status.isBlank()) { query.filters.put("status", status); selected.put("status", status); }
        EntityStore.Page result = store.list(v, e, query);

        List<Map<String, Object>> facets = new ArrayList<>();
        for (EntityDef.Field f : e.facetFields()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("field", f);
            m.put("options", facetOptions(v, e, f, principal.getName(), admin));
            facets.add(m);
        }
        model.addAttribute("e", e);
        model.addAttribute("result", result);
        model.addAttribute("facets", facets);
        model.addAttribute("selected", selected);
        model.addAttribute("q", q);
        model.addAttribute("mine", mine);
        model.addAttribute("canCreate", e.userCreatable || (admin && e.adminEditable));
        model.addAttribute("basketable", v.hasBasket() && v.basket.catalogEntity.equals(e.key));
        model.addAttribute("pageTitle", e.plural);
        model.addAttribute("canEdit", admin && e.adminEditable);
        return "vertical/list";
    }

    private List<String[]> facetOptions(VerticalDef v, EntityDef e, EntityDef.Field f, String user, boolean admin) {
        List<String[]> out = new ArrayList<>();
        if (f.isSelect()) {
            for (String o : f.options) out.add(new String[] { o, o });
        } else if (f.isRef()) {
            for (EntityStore.Option o : store.options(v, f, user, admin)) out.add(new String[] { String.valueOf(o.id), o.label });
        } else {
            for (String s : store.jdbc().queryForList("SELECT DISTINCT " + f.column + " FROM " + e.table + " WHERE " + f.column + " IS NOT NULL ORDER BY " + f.column, String.class))
                out.add(new String[] { s, s });
        }
        return out;
    }

    // ---------------------------------------------------------------- detail

    @GetMapping("/{vk}/{ek}/{id:\\d+}")
    public String detail(@PathVariable String vk, @PathVariable String ek, @PathVariable long id, Principal principal, Authentication auth,
                         HttpSession session, Model model) {
        VerticalDef v = prepare(vk, principal, auth, session, model);
        boolean admin = PlatformSecurity.isAdmin(auth);
        EntityDef e = entity(v, ek, admin);
        Map<String, Object> rec = store.find(e, id);
        if (rec == null || (e.isRecord() && !admin && !principal.getName().equals(rec.get("username"))))
            throw new PlatformException(e.label + " not found.", 404);
        store.decorate(v, e, rec);

        List<Map<String, Object>> children = new ArrayList<>();
        for (EntityDef.Child c : e.children) {
            EntityDef ce = v.entity(c.entity);
            if (ce == null) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("child", c);
            m.put("entity", ce);
            m.put("rows", store.children(v, e, c, id, 25));
            children.add(m);
        }
        boolean owner = principal.getName().equals(rec.get("username"));
        List<EntityDef.Action> actions = new ArrayList<>();
        for (EntityDef.Action a : e.actions) {
            if (!(admin || (owner && !a.adminOnly))) continue;
            if (!a.from.isEmpty() && !a.from.contains(rec.get("status"))) continue;
            actions.add(a);
        }
        model.addAttribute("e", e);
        model.addAttribute("rec", rec);
        model.addAttribute("children", children);
        model.addAttribute("actions", actions);
        model.addAttribute("isOwner", owner);
        model.addAttribute("canEdit", admin && e.adminEditable);
        model.addAttribute("basketable", v.hasBasket() && v.basket.catalogEntity.equals(e.key));
        model.addAttribute("pageTitle", e.label);
        return "vertical/detail";
    }

    // ------------------------------------------------------------ create/edit

    @GetMapping("/{vk}/{ek}/new")
    public String newForm(@PathVariable String vk, @PathVariable String ek, Principal principal, Authentication auth, HttpSession session,
                          Model model, @RequestParam Map<String, String> prefill) {
        VerticalDef v = prepare(vk, principal, auth, session, model);
        boolean admin = PlatformSecurity.isAdmin(auth);
        EntityDef e = entity(v, ek, admin);
        if (!(e.userCreatable || (admin && e.adminEditable))) throw new PlatformException("You cannot create " + e.plural.toLowerCase() + " here.", 403);
        return form(v, e, null, new LinkedHashMap<>(prefill), principal, admin, model);
    }

    @GetMapping("/{vk}/{ek}/{id:\\d+}/edit")
    public String editForm(@PathVariable String vk, @PathVariable String ek, @PathVariable long id, Principal principal, Authentication auth,
                           HttpSession session, Model model) {
        VerticalDef v = prepare(vk, principal, auth, session, model);
        boolean admin = PlatformSecurity.isAdmin(auth);
        EntityDef e = entity(v, ek, admin);
        if (!(admin && e.adminEditable)) throw new PlatformException("Only administrators can change " + e.plural.toLowerCase() + ".", 403);
        Map<String, Object> rec = store.find(e, id);
        if (rec == null) throw new PlatformException(e.label + " not found.", 404);
        Map<String, String> values = new LinkedHashMap<>();
        for (EntityDef.Field f : e.formFields()) {
            Object o = rec.get(f.column);
            values.put(f.column, o == null ? "" : formValue(f, o));
        }
        return form(v, e, id, values, principal, admin, model);
    }

    private static String formValue(EntityDef.Field f, Object o) {
        if (f.type == EntityDef.Type.DATETIME && o instanceof java.sql.Timestamp t) return t.toLocalDateTime().withNano(0).toString().substring(0, 16);
        if (f.type == EntityDef.Type.DATE && o instanceof java.sql.Date d) return d.toLocalDate().toString();
        if (o instanceof BigDecimal b) return b.stripTrailingZeros().toPlainString();
        return o.toString();
    }

    private String form(VerticalDef v, EntityDef e, Long id, Map<String, String> values, Principal principal, boolean admin, Model model) {
        Map<String, List<EntityStore.Option>> options = new LinkedHashMap<>();
        for (EntityDef.Field f : e.formFields()) if (f.isRef()) options.put(f.column, store.options(v, f, principal.getName(), admin));
        model.addAttribute("e", e);
        model.addAttribute("editId", id);
        model.addAttribute("values", values);
        model.addAttribute("refOptions", options);
        model.addAttribute("pageTitle", id == null ? e.createLabel : "Edit " + e.label.toLowerCase());
        return "vertical/form";
    }

    @PostMapping("/{vk}/{ek}")
    public String create(@PathVariable String vk, @PathVariable String ek, @RequestParam Map<String, String> params, Principal principal,
                         Authentication auth, HttpSession session, Model model, RedirectAttributes flash) {
        VerticalDef v = prepare(vk, principal, auth, session, model);
        boolean admin = PlatformSecurity.isAdmin(auth);
        EntityDef e = entity(v, ek, admin);
        try {
            long id = service.create(vk, ek, params, principal.getName(), admin);
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, e.label + " saved.");
            return "redirect:/v/" + vk + "/" + ek + (e.isRecord() ? "/" + id : "");
        } catch (PlatformException ex) {
            model.addAttribute(MODEL_ATT_ERROR_MSG, ex.getMessage());
            return form(v, e, null, new LinkedHashMap<>(params), principal, admin, model);
        }
    }

    @PostMapping("/{vk}/{ek}/{id:\\d+}")
    public String update(@PathVariable String vk, @PathVariable String ek, @PathVariable long id, @RequestParam Map<String, String> params,
                         Principal principal, Authentication auth, HttpSession session, Model model, RedirectAttributes flash) {
        VerticalDef v = prepare(vk, principal, auth, session, model);
        boolean admin = PlatformSecurity.isAdmin(auth);
        EntityDef e = entity(v, ek, admin);
        try {
            service.update(vk, ek, id, params, principal.getName(), admin);
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, e.label + " updated.");
            return "redirect:/v/" + vk + "/" + ek + "/" + id;
        } catch (PlatformException ex) {
            model.addAttribute(MODEL_ATT_ERROR_MSG, ex.getMessage());
            return form(v, e, id, new LinkedHashMap<>(params), principal, admin, model);
        }
    }

    @PostMapping("/{vk}/{ek}/{id:\\d+}/delete")
    public String delete(@PathVariable String vk, @PathVariable String ek, @PathVariable long id, Principal principal, Authentication auth, RedirectAttributes flash) {
        requireDemoVertical(vk);
        try {
            service.delete(vk, ek, id, principal.getName(), PlatformSecurity.isAdmin(auth));
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Deleted.");
        } catch (PlatformException ex) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, ex.getMessage());
            return "redirect:/v/" + vk + "/" + ek + "/" + id;
        }
        return "redirect:/v/" + vk + "/" + ek;
    }

    @PostMapping("/{vk}/{ek}/{id:\\d+}/actions/{action}")
    public String action(@PathVariable String vk, @PathVariable String ek, @PathVariable long id, @PathVariable String action,
                         Principal principal, Authentication auth, RedirectAttributes flash) {
        VerticalDef v = requireDemoVertical(vk);
        try {
            service.action(vk, ek, id, action, principal.getName(), PlatformSecurity.isAdmin(auth));
            EntityDef.Action a = v.entity(ek).action(action);
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Done: " + (a == null ? action : a.label) + ".");
        } catch (PlatformException ex) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, ex.getMessage());
        }
        return "redirect:/v/" + vk + "/" + ek + "/" + id;
    }

    // ---------------------------------------------------------------- basket

    @GetMapping("/{vk}/basket")
    public String basketView(@PathVariable String vk, Principal principal, Authentication auth, HttpSession session, Model model) {
        VerticalDef v = prepare(vk, principal, auth, session, model);
        if (!v.hasBasket()) throw new PlatformException("There is no basket here.", 404);
        EntityDef orderE = v.entity(v.basket.orderEntity);
        Map<String, List<EntityStore.Option>> options = new LinkedHashMap<>();
        List<EntityDef.Field> extras = new ArrayList<>();
        for (String col : v.basket.extraColumns) {
            EntityDef.Field f = orderE.field(col);
            extras.add(f);
            if (f.isRef()) options.put(f.column, store.options(v, f, principal.getName(), PlatformSecurity.isAdmin(auth)));
        }
        model.addAttribute("view", basket.view(session, vk));
        model.addAttribute("extras", extras);
        model.addAttribute("emptyValues", new LinkedHashMap<String, String>());
        model.addAttribute("refOptions", options);
        model.addAttribute("pageTitle", "Basket");
        return "vertical/basket";
    }

    @PostMapping("/{vk}/basket/add")
    public String basketAdd(@PathVariable String vk, @RequestParam long productId, @RequestParam(defaultValue = "1") int qty,
                            @RequestParam(required = false) String back, HttpSession session, RedirectAttributes flash) {
        requireDemoVertical(vk);
        try {
            basket.add(session, vk, productId, qty);
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Added to your basket.");
        } catch (PlatformException ex) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, ex.getMessage());
        }
        return "redirect:" + safeBack(back, "/v/" + vk + "/basket");
    }

    @PostMapping("/{vk}/basket/update")
    public String basketUpdate(@PathVariable String vk, @RequestParam long productId, @RequestParam int qty, HttpSession session) {
        requireDemoVertical(vk);
        basket.set(session, vk, productId, qty);
        return "redirect:/v/" + vk + "/basket";
    }

    @PostMapping("/{vk}/basket/checkout")
    public String checkout(@PathVariable String vk, @RequestParam Map<String, String> params, Principal principal, Authentication auth,
                           HttpSession session, RedirectAttributes flash) {
        VerticalDef v = requireDemoVertical(vk);
        try {
            long id = basket.checkout(session, vk, params, principal.getName(), PlatformSecurity.isAdmin(auth));
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Thank you - your order has been placed.");
            return "redirect:/v/" + vk + "/" + v.basket.orderEntity + "/" + id;
        } catch (PlatformException ex) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, ex.getMessage());
            return "redirect:/v/" + vk + "/basket";
        }
    }

    private static String safeBack(String back, String fallback) {
        return back != null && back.startsWith("/v/") && !back.contains("//") && !back.contains("\\") ? back : fallback;
    }

    // -------------------------------------------------------------- plumbing

    /** Resolves the vertical, enforces "enabled", and fills the shared page model (menu, basket count, theme). */
    private VerticalDef prepare(String vk, Principal principal, Authentication auth, HttpSession session, Model model) {
        VerticalDef v = requireDemoVertical(vk);
        boolean admin = PlatformSecurity.isAdmin(auth);
        if (!admin && !settings.isEnabled(vk)) throw new PlatformException("This demo is currently switched off by the administrator.", 503);
        setDisplayDefaults(principal, model);
        model.addAttribute("v", v);
        model.addAttribute("vEnabled", settings.isEnabled(vk));
        model.addAttribute("basketCount", v.hasBasket() ? basket.count(session, vk) : 0);
        return v;
    }

    private VerticalDef requireDemoVertical(String vk) {
        VerticalDef v = registry.get(vk);
        if (v == null) throw new PlatformException("Unknown demo '" + vk + "'.", 404);
        if (v.builtIn) throw new PlatformException("Use the banking menu for DigiBank.", 404);
        return v;
    }

    private EntityDef entity(VerticalDef v, String ek, boolean admin) {
        EntityDef e = v.entity(ek);
        if (e == null || (e.hidden && !admin)) throw new PlatformException("Unknown item type '" + ek + "'.", 404);
        return e;
    }

    @ExceptionHandler(PlatformException.class)
    public String handle(PlatformException ex, Principal principal, Model model, HttpServletResponse res, jakarta.servlet.http.HttpServletRequest req) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("/v/([a-z0-9_-]+)").matcher(req.getRequestURI());
        if (m.find()) {
            VerticalDef vd = registry.get(m.group(1));
            if (vd != null && !vd.builtIn) { model.addAttribute("v", vd); model.addAttribute("basketCount", 0); }
        }
        res.setStatus(ex.getStatus() >= 400 ? ex.getStatus() : HttpStatus.BAD_REQUEST.value());
        if (principal != null) setDisplayDefaults(principal, model);
        model.addAttribute("message", ex.getMessage());
        model.addAttribute("status", ex.getStatus());
        model.addAttribute("pageTitle", "Sorry");
        return "vertical/message";
    }
}
