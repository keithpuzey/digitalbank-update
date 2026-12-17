package io.digisic.bank.controller.web;

import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import io.digisic.bank.platform.EntityDef;
import io.digisic.bank.platform.PlatformException;
import io.digisic.bank.platform.VerticalDef;
import io.digisic.bank.platform.VerticalRegistry;
import io.digisic.bank.platform.VerticalSettings;

/**
 * Public front door: the landing page describing every demo environment ("/") and one shareable page per
 * demo ("/demo/{key}"). The pages are open to everyone; launching a demo asks for a sign-in and then returns
 * to the demo (Spring Security remembers the requested /v/... URL).
 */
@Controller
public class WebPortalController {

    @Autowired private VerticalRegistry registry;
    @Autowired private VerticalSettings settings;
    @Autowired private io.digisic.bank.platform.SiteContent siteContent;

    @GetMapping("/")
    public String landing(Principal principal, Model model) {
        List<Map<String, Object>> cards = new ArrayList<>();
        for (VerticalDef v : registry.all()) cards.add(card(v));
        model.addAttribute("cards", cards);
        model.addAttribute("signedIn", principal != null);
        model.addAttribute("total", cards.size());
        model.addAttribute("pageTitle", "Welcome");
        return "portal/landing";
    }

    @GetMapping({ "/demo", "/demo/" })
    public String demoIndex() {
        return "redirect:/";
    }

    /** A demo's public website: what a real business in that industry would show, with a Login button. */
    @GetMapping("/demo/{key}")
    public String site(@PathVariable String key, Principal principal, Model model) {
        if ("policy".equals(key)) return "redirect:/policy"; // DigiPolicy is an open website: no sign-in page in between
        VerticalDef v = registry.get(key);
        if (v == null) throw new PlatformException("There is no demo called '" + key + "'.", 404);
        Map<String, Object> c = card(v);
        model.addAttribute("c", c);
        model.addAttribute("v", v);
        model.addAttribute("signedIn", principal != null);
        model.addAttribute("pageTitle", v.name);
        if (v.builtIn) return "site/bank";
        Map<String, Object> s = siteContent.get(key);
        if (s == null) return "redirect:/demo/" + key + "/about";
        model.addAttribute("s", s);
        Object to = s.get("cta2To");
        String t = to == null ? "offerings" : to.toString();
        model.addAttribute("moreLoginRole", t.startsWith("login:") ? t.substring(6) : null);
        model.addAttribute("moreAnchor", t.startsWith("login:") ? "offerings" : t);
        return "site/business";
    }

    /** Technical overview of a demo (what it covers, scenarios and entry points). */
    @GetMapping("/demo/{key}/about")
    public String demo(@PathVariable String key, Principal principal, Model model) {
        VerticalDef v = registry.get(key);
        if (v == null) throw new PlatformException("There is no demo called '" + key + "'.", 404);
        Map<String, Object> c = card(v);
        List<Map<String, String>> tiles = new ArrayList<>();
        Set<String> actions = new LinkedHashSet<>();
        for (EntityDef e : v.menuEntities()) {
            Map<String, String> t = new LinkedHashMap<>();
            t.put("label", e.plural);
            t.put("icon", e.icon);
            t.put("text", e.intro == null ? "" : e.intro);
            t.put("url", "/v/" + v.key + "/" + e.key);
            tiles.add(t);
            for (EntityDef.Action a : e.actions) actions.add(a.label);
        }
        List<Map<String, Object>> others = new ArrayList<>();
        for (VerticalDef o : registry.all()) if (!o.key.equals(key)) others.add(card(o));
        model.addAttribute("c", c);
        model.addAttribute("v", v);
        model.addAttribute("tiles", tiles);
        model.addAttribute("actions", actions);
        model.addAttribute("others", others);
        model.addAttribute("signedIn", principal != null);
        model.addAttribute("pageTitle", v.name);
        return "portal/demo";
    }

    /** The demo's own sign-in page. It posts to the shared /login but carries the vertical so the user stays in it. */
    @GetMapping("/v/{key}/login")
    public String verticalLogin(@PathVariable String key, @org.springframework.web.bind.annotation.RequestParam(required = false) String role,
                                Principal principal, jakarta.servlet.http.HttpSession session, Model model) {
        VerticalDef v = registry.get(key);
        if (v == null || v.builtIn) throw new PlatformException("There is no demo called '" + key + "'.", 404);
        if (principal != null) {
            if (v.role(role) != null) session.setAttribute("vt.role." + key, role);
            return "redirect:/v/" + key;
        }
        model.addAttribute("v", v);
        model.addAttribute("role", v.role(role));
        model.addAttribute("pageTitle", "Sign in to " + v.name);
        return "portal/login";
    }

    @org.springframework.web.bind.annotation.ExceptionHandler(PlatformException.class)
    public String missing(PlatformException ex, Model model, jakarta.servlet.http.HttpServletResponse res) {
        res.setStatus(ex.getStatus());
        model.addAttribute("c", null);
        model.addAttribute("message", ex.getMessage());
        model.addAttribute("pageTitle", "Not found");
        return "portal/missing";
    }

    private Map<String, Object> card(VerticalDef v) {
        Map<String, Object> m = new LinkedHashMap<>();
        VerticalSettings.Setting s = settings.get(v.key);
        m.put("v", v);
        m.put("live", v.builtIn || s == null || s.isEnabled());
        m.put("launch", v.builtIn ? v.homeUrl : "/v/" + v.key);
        m.put("page", "/demo/" + v.key);
        m.put("entities", v.menuEntities().size());
        return m;
    }
}
