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

import io.digisic.bank.model.security.Users;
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
    @Autowired private io.digisic.bank.service.UserService userService;
    @Autowired private DemoDataService demo;
    @Autowired private HttpSession httpSession;
    @Autowired private io.digisic.bank.platform.VFmt vfmt;

    // ----------------------------------------------------------------- roles / first visit

    private static String roleAttr(String vk) { return "vt.role." + vk; }

    /** The scenario role (doctor, patient ...) the user is acting as in this demo, or null when the demo has none. */
    private String role(VerticalDef v) {
        if (!v.hasRoles()) return null;
        Object r = httpSession.getAttribute(roleAttr(v.key));
        return r instanceof String s && v.roles.containsKey(s) ? s : v.defaultRole;
    }

    /** First visit of a signed-in user to a demo: load their sample data once. Later visits and "Clear my data" never reload it. */
    @ModelAttribute
    public void autoSample(@PathVariable Map<String, String> vars, Principal principal, jakarta.servlet.http.HttpServletRequest req) {
        String vk = vars.get("vk");
        if (vk == null || principal == null || !"GET".equals(req.getMethod())) return;
        VerticalDef v = registry.get(vk);
        if (v == null || v.builtIn) return;
        try {
            demo.ensureSampleData(vk, principal.getName());
        } catch (Exception ignored) { /* never block the page because sample data failed */ }
    }

    @GetMapping("/{vk}/role/{rk}")
    public String switchRole(@PathVariable String vk, @PathVariable String rk, HttpSession session) {
        VerticalDef v = requireDemoVertical(vk);
        if (v.role(rk) != null) session.setAttribute(roleAttr(vk), rk);
        return "redirect:/v/" + vk;
    }

    // ------------------------------------------------------------------ home

    @GetMapping("/{vk}")
    public String home(@PathVariable String vk, Principal principal, Authentication auth, HttpSession session, Model model) {
        VerticalDef v = prepare(vk, principal, auth, session, model);
        boolean admin = PlatformSecurity.isAdmin(auth);
        List<Map<String, Object>> kpis = new ArrayList<>();
        String rk = role(v);
        for (VerticalDef.Kpi k : v.kpis) {
            if (k.role != null && !k.role.equals(rk)) continue;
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
            if (!e.visibleTo(rk)) continue;
            boolean all = e.seesAll(false, rk);
            List<Map<String, Object>> rows = store.recent(v, e, all ? null : principal.getName(), 5);
            if (rows.isEmpty()) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("all", all);
            m.put("entity", e);
            m.put("rows", rows);
            mine.add(m);
        }
        model.addAttribute("kpis", kpis);
        model.addAttribute("isAdmin", admin);
        model.addAttribute("mine", mine);
        model.addAttribute("hasData", !mine.isEmpty());
        model.addAttribute("pageTitle", v.name);

        // pieces that the themed home screens draw: featured catalogue items, a board of the first board-style entity, and the latest rows by entity
        Map<String, Object> byKey = new LinkedHashMap<>();
        for (Map<String, Object> m : mine) byKey.put(((EntityDef) m.get("entity")).key, m);
        model.addAttribute("mineBy", byKey);
        for (EntityDef e : v.menuEntities(rk)) {
            if (e.grid && !model.containsAttribute("featured")) {
                EntityStore.Query q = new EntityStore.Query();
                q.size = 8;
                store.refreshOptions(e);
                model.addAttribute("featuredEntity", e);
                model.addAttribute("featured", store.list(v, e, q).rows);
                model.addAttribute("featuredCanBasket", v.hasBasket() && v.basket.catalogEntity.equals(e.key));
                List<Map<String, Object>> facets = new ArrayList<>();
                for (EntityDef.Field f : e.facetFields()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("field", f);
                    m.put("options", facetOptions(v, e, f, principal.getName(), admin));
                    facets.add(m);
                }
                model.addAttribute("featuredFacets", facets);
            }
            if ("board".equals(e.view) && !model.containsAttribute("board")) {
                EntityStore.Query q = new EntityStore.Query();
                q.size = 100;
                if (!e.seesAll(admin, rk)) q.owner = principal.getName();
                List<Map<String, Object>> cols = new ArrayList<>();
                List<Map<String, Object>> rows = store.list(v, e, q).rows;
                for (String st : e.statuses) {
                    Map<String, Object> c = new LinkedHashMap<>();
                    List<Map<String, Object>> in = new ArrayList<>();
                    BigDecimal sum = BigDecimal.ZERO;
                    for (Map<String, Object> r : rows) if (st.equals(r.get("status"))) {
                        in.add(r);
                        if (e.priceField != null && r.get(e.priceField) instanceof Number n) sum = sum.add(new BigDecimal(n.toString()));
                    }
                    c.put("status", st); c.put("rows", in); c.put("sum", sum);
                    cols.add(c);
                }
                model.addAttribute("boardEntity", e);
                model.addAttribute("board", cols);
            }
        }
        String kind = v.homeKind == null ? "dashboard" : v.homeKind;
        if ("travel".equals(kind)) {
            EntityDef eo = v.entity("offer"), eb = v.entity("booking");
            model.addAttribute("tabStays", eo != null && eo.visibleTo(role(v)));
            model.addAttribute("tabTrips", eb != null && eb.visibleTo(role(v)));
        }
        return "vertical/home-" + kind;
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
        Map<String, String> targets = new LinkedHashMap<>();
        targets.put(v.lookup.entity, v.lookup.column);
        targets.putAll(v.lookup.also);
        for (Map.Entry<String, String> t : targets.entrySet()) {
            EntityDef e = v.entity(t.getKey());
            List<Map<String, Object>> rows = store.jdbc().queryForList("SELECT id, username FROM " + e.table + " WHERE UPPER(" + t.getValue() + ") = ?", q.trim().toUpperCase());
            for (Map<String, Object> r : rows) {
                if (PlatformSecurity.isAdmin(auth) || principal.getName().equals(r.get("username")))
                    return "redirect:/v/" + vk + "/" + e.key + "/" + r.get("id");
            }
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
        query.size = "board".equals(e.view) ? 100 : "agenda".equals(e.view) ? 30 : e.grid ? 12 : 15;
        String rk = role(v);
        boolean seeAll = e.seesAll(admin, rk);
        if (e.isRecord() && (!seeAll || mine)) query.owner = principal.getName();
        Map<String, String> selected = new LinkedHashMap<>();
        for (EntityDef.Field f : e.facetFields()) {
            String val = all.get("f_" + f.column);
            if (val != null && !val.isBlank()) { query.filters.put(f.column, val); selected.put(f.column, val); }
        }
        String status = all.get("f_status");
        if (e.hasStatus() && status != null && !status.isBlank()) { query.filters.put("status", status); selected.put("status", status); }
        store.refreshOptions(e);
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
        model.addAttribute("canCreate", e.canCreate(admin, rk));
        model.addAttribute("seesAll", seeAll);
        model.addAttribute("basketable", v.hasBasket() && v.basket.catalogEntity.equals(e.key));
        model.addAttribute("pageTitle", e.plural);
        model.addAttribute("canEdit", e.canEdit(admin, rk));
        return "vertical/list";
    }

    private List<String[]> facetOptions(VerticalDef v, EntityDef e, EntityDef.Field f, String user, boolean admin) {
        List<String[]> out = new ArrayList<>();
        if (f.isSelect()) {
            for (String o : f.options) out.add(new String[] { o, o });
        } else if (f.isRef()) {
            EntityDef target = v.entity(f.refEntity);
            boolean sees = target != null && target.seesAll(admin, role(v));
            for (EntityStore.Option o : store.options(v, f, user, sees)) out.add(new String[] { String.valueOf(o.id), o.label });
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
        String rk = role(v);
        if (rec == null || (e.isRecord() && !e.seesAll(admin, rk) && !principal.getName().equals(rec.get("username"))))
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
            m.put("linkable", admin || ce.visibleTo(rk));     // a role that cannot open the child's own pages gets plain text, not links that 404
            children.add(m);
        }
        boolean owner = principal.getName().equals(rec.get("username"));
        List<EntityDef.Action> actions = new ArrayList<>();
        for (EntityDef.Action a : e.actions) {
            if (!a.allowed(admin, rk, e.ownsAs(rk, owner))) continue;
            if (!a.from.isEmpty() && !a.from.contains(rec.get("status"))) continue;
            actions.add(a);
        }
        model.addAttribute("e", e);
        model.addAttribute("rec", rec);
        model.addAttribute("children", children);
        model.addAttribute("actions", actions);
        model.addAttribute("isOwner", owner);
        model.addAttribute("canEdit", e.canEdit(admin, rk));
        model.addAttribute("seesAll", e.seesAll(admin, rk));
        model.addAttribute("basketable", v.hasBasket() && v.basket.catalogEntity.equals(e.key));
        model.addAttribute("pageTitle", e.label);
        return "vertical/detail";
    }

    // ------------------------------------------------------------ create/edit

    @GetMapping("/{vk}/{ek}/new")
    public String newForm(@PathVariable String vk, @PathVariable String ek, Principal principal, Authentication auth, HttpSession session,
                          Model model, @RequestParam Map<String, String> prefill) {
        if ("travel".equals(vk) && ("flight_booking".equals(ek) || "train_booking".equals(ek))) {      // flights and trains use the step-by-step booking flow
            String mode = ek.startsWith("flight") ? "flight" : "train";
            String sid = prefill.get(mode + "_id");
            return "redirect:/v/travel/trip/" + mode + (sid != null && sid.matches("\\d+") ? "/" + sid + "/options" : "");
        }
        VerticalDef v = prepare(vk, principal, auth, session, model);
        boolean admin = PlatformSecurity.isAdmin(auth);
        EntityDef e = entity(v, ek, admin);
        if (!e.canCreate(admin, role(v))) throw new PlatformException("You cannot create " + e.plural.toLowerCase() + " here.", 403);
        Map<String, String> start = new LinkedHashMap<>(prefill);
        ProfileDefaults.apply(e.formFields(), start, profileOf(principal));
        return form(v, e, null, start, principal, admin, model);
    }

    /** The signed-in user's profile values used to start forms (address, name, email, date of birth). */
    private Map<String, String> profileOf(Principal principal) {
        return ProfileDefaults.of(principal == null ? null : userService.findByUsername(principal.getName()));
    }

    @GetMapping("/{vk}/{ek}/{id:\\d+}/edit")
    public String editForm(@PathVariable String vk, @PathVariable String ek, @PathVariable long id, Principal principal, Authentication auth,
                           HttpSession session, Model model) {
        VerticalDef v = prepare(vk, principal, auth, session, model);
        boolean admin = PlatformSecurity.isAdmin(auth);
        EntityDef e = entity(v, ek, admin);
        if (!e.canEdit(admin, role(v))) throw new PlatformException("You are not allowed to change " + e.plural.toLowerCase() + ".", 403);
        Map<String, Object> rec = store.find(e, id);
        if (rec == null) throw new PlatformException(e.label + " not found.", 404);
        Map<String, String> values = new LinkedHashMap<>();
        for (EntityDef.Field f : e.formFields()) {
            Object o = rec.get(f.column);
            values.put(f.column, o == null ? "" : (f.type == EntityDef.Type.MONEY && o instanceof BigDecimal mb ? vfmt.toDisplayPlain(mb) : formValue(f, o)));
        }
        return form(v, e, id, values, principal, admin, model);
    }

    private static String formValue(EntityDef.Field f, Object o) {
        if (f.type == EntityDef.Type.DATETIME && o instanceof java.sql.Timestamp t) return t.toLocalDateTime().withNano(0).toString().substring(0, 16);
        if (f.type == EntityDef.Type.DATE && o instanceof java.sql.Date d) return d.toLocalDate().toString();
        if (o instanceof BigDecimal b) return b.stripTrailingZeros().toPlainString();
        return o.toString();
    }

    /** Amounts typed in the display currency are converted to USD (what is stored) before they reach the service. */
    private Map<String, String> toUsd(EntityDef e, Map<String, String> params) {
        Map<String, String> out = new LinkedHashMap<>(params);
        for (EntityDef.Field f : e.formFields())
            if (f.type == EntityDef.Type.MONEY && out.get(f.column) != null) out.put(f.column, vfmt.toUsd(out.get(f.column)));
        return out;
    }

    private String form(VerticalDef v, EntityDef e, Long id, Map<String, String> values, Principal principal, boolean admin, Model model) {
        store.refreshOptions(e);
        Map<String, List<EntityStore.Option>> options = new LinkedHashMap<>();
        for (EntityDef.Field f : e.formFields()) if (f.isRef()) {
            EntityDef target = v.entity(f.refEntity);
            options.put(f.column, store.options(v, f, principal.getName(), target != null && target.seesAll(admin, role(v))));
        }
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
            long id = service.create(vk, ek, toUsd(e, params), principal.getName(), admin, role(v));
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, e.label + " saved.");
            return "redirect:/v/" + vk + "/" + ek + (e.isRecord() ? "/" + id : "");
        } catch (PlatformException ex) {
            model.addAttribute(MODEL_ATT_ERROR_MSG, vfmt.localise(ex.getMessage()));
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
            service.update(vk, ek, id, toUsd(e, params), principal.getName(), admin, role(v));
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, e.label + " updated.");
            return "redirect:/v/" + vk + "/" + ek + "/" + id;
        } catch (PlatformException ex) {
            model.addAttribute(MODEL_ATT_ERROR_MSG, vfmt.localise(ex.getMessage()));
            return form(v, e, id, new LinkedHashMap<>(params), principal, admin, model);
        }
    }

    @PostMapping("/{vk}/{ek}/{id:\\d+}/delete")
    public String delete(@PathVariable String vk, @PathVariable String ek, @PathVariable long id, Principal principal, Authentication auth, RedirectAttributes flash) {
        VerticalDef v = requireDemoVertical(vk);
        try {
            service.delete(vk, ek, id, principal.getName(), PlatformSecurity.isAdmin(auth), role(v));
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Deleted.");
        } catch (PlatformException ex) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, vfmt.localise(ex.getMessage()));
            return "redirect:/v/" + vk + "/" + ek + "/" + id;
        }
        return "redirect:/v/" + vk + "/" + ek;
    }

    @PostMapping("/{vk}/{ek}/{id:\\d+}/actions/{action}")
    public String action(@PathVariable String vk, @PathVariable String ek, @PathVariable long id, @PathVariable String action,
                         Principal principal, Authentication auth, RedirectAttributes flash) {
        VerticalDef v = requireDemoVertical(vk);
        try {
            service.action(vk, ek, id, action, principal.getName(), PlatformSecurity.isAdmin(auth), role(v));
            EntityDef.Action a = v.entity(ek).action(action);
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Done: " + (a == null ? action : a.label) + ".");
        } catch (PlatformException ex) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, vfmt.localise(ex.getMessage()));
        }
        return "redirect:/v/" + vk + "/" + ek + "/" + id;
    }

    // ---------------------------------------------------------------- my profile

    /** The signed-in user's profile, inside the demo's own layout (the bank has the same page at /user/profile). */
    @GetMapping("/{vk}/profile")
    public String profileView(@PathVariable String vk, Principal principal, Authentication auth, HttpSession session, Model model) {
        prepare(vk, principal, auth, session, model);
        Users user = userService.findByUsername(principal.getName());
        return profilePage(user, model);
    }

    @PostMapping("/{vk}/profile")
    public String profileSave(@PathVariable String vk, Principal principal, Authentication auth, HttpSession session, Model model,
                              @ModelAttribute("userProfile") io.digisic.bank.model.UserProfile updated) {
        prepare(vk, principal, auth, session, model);
        Users user = userService.findByUsername(principal.getName());
        boolean phonesOk = phoneOk(updated.getHomePhone(), true) && phoneOk(updated.getMobilePhone(), false) && phoneOk(updated.getWorkPhone(), false);
        if (blank(updated.getFirstName()) || blank(updated.getLastName()) || blank(updated.getAddress()) || blank(updated.getLocality())
                || blank(updated.getRegion()) || blank(updated.getPostalCode()) || blank(updated.getCountry())) {
            model.addAttribute(MODEL_ATT_ERROR_MSG, "Please fill in your name and address.");
            return profilePage(user, updated, model);
        }
        if (!phonesOk) {
            model.addAttribute(MODEL_ATT_ERROR_MSG, io.digisic.bank.util.Messages.USER_PHONE_GENERIC_FORMAT);
            return profilePage(user, updated, model);
        }
        user = userService.updateUserProfile(user, updated);
        model.addAttribute(MODEL_ATT_SUCCESS_MSG, io.digisic.bank.util.Messages.USER_PROFILE_UPDATED);
        return profilePage(user, model);
    }

    private String profilePage(Users user, Model model) { return profilePage(user, user.getUserProfile(), model); }

    private String profilePage(Users user, io.digisic.bank.model.UserProfile shown, Model model) {
        model.addAttribute("userProfile", shown);
        model.addAttribute("profileEmail", user.getUserProfile().getEmailAddress());
        model.addAttribute("profileDob", user.getUserProfile().getDob());
        model.addAttribute("pageTitle", "My profile");
        return "vertical/profile";
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }

    private static boolean phoneOk(String s, boolean required) {
        if (blank(s)) return !required;
        return s.matches(io.digisic.bank.util.Patterns.USER_PHONE_REQ);
    }

    // ---------------------------------------------------------------- basket

    @GetMapping("/{vk}/basket")
    public String basketView(@PathVariable String vk, Principal principal, Authentication auth, HttpSession session, Model model) {
        VerticalDef v = prepare(vk, principal, auth, session, model);
        if (!v.hasBasket()) throw new PlatformException("There is no basket here.", 404);
        EntityDef orderE = v.entity(v.basket.orderEntity);
        Map<String, List<EntityStore.Option>> options = new LinkedHashMap<>();
        List<EntityDef.Field> extras = new ArrayList<>();
        boolean couponBox = basket.supportsCoupon(v);
        for (String col : v.basket.extraColumns) {
            if (couponBox && "coupon_code".equals(col)) continue;       // entered in the coupon box above the totals instead
            EntityDef.Field f = orderE.field(col);
            extras.add(f);
            if (f.isRef()) options.put(f.column, store.options(v, f, principal.getName(), PlatformSecurity.isAdmin(auth)));
        }
        model.addAttribute("couponBox", couponBox);
        model.addAttribute("view", basket.quote(session, vk, principal.getName(), PlatformSecurity.isAdmin(auth)));
        model.addAttribute("extras", extras);
        Map<String, String> start = new LinkedHashMap<>();
        ProfileDefaults.apply(extras, start, profileOf(principal));
        model.addAttribute("emptyValues", start);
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
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, vfmt.localise(ex.getMessage()));
        }
        return "redirect:" + safeBack(back, "/v/" + vk + "/basket");
    }

    @PostMapping("/{vk}/basket/update")
    public String basketUpdate(@PathVariable String vk, @RequestParam long productId, @RequestParam int qty, HttpSession session) {
        requireDemoVertical(vk);
        basket.set(session, vk, productId, qty);
        return "redirect:/v/" + vk + "/basket";
    }

    @PostMapping("/{vk}/basket/coupon")
    public String applyCoupon(@PathVariable String vk, @RequestParam(defaultValue = "") String code, Principal principal, Authentication auth,
                              HttpSession session, RedirectAttributes flash) {
        requireDemoVertical(vk);
        try {
            String applied = basket.applyCoupon(session, vk, code, principal.getName(), PlatformSecurity.isAdmin(auth));
            flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Coupon " + applied + " applied.");
        } catch (PlatformException ex) {
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, vfmt.localise(ex.getMessage()));
        }
        return "redirect:/v/" + vk + "/basket";
    }

    @PostMapping("/{vk}/basket/coupon/remove")
    public String removeCoupon(@PathVariable String vk, HttpSession session, RedirectAttributes flash) {
        requireDemoVertical(vk);
        basket.removeCoupon(session, vk);
        flash.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Coupon removed.");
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
            flash.addFlashAttribute(MODEL_ATT_ERROR_MSG, vfmt.localise(ex.getMessage()));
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
        if (!admin && !settings.isEnabled(vk)) throw new PlatformException("This demo is currently currently unavailable.", 503);
        setDisplayDefaults(principal, model);
        String rk = role(v);
        model.addAttribute("role", v.role(rk));
        model.addAttribute("roleKey", rk);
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
        if (e == null || (e.hidden && !admin) || (!admin && !e.visibleTo(role(v)))) throw new PlatformException("Unknown item type '" + ek + "'.", 404);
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
