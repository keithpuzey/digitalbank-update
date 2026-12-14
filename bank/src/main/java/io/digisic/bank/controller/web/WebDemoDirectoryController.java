package io.digisic.bank.controller.web;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The Demo Directory: the sample pages and partner sites that the original Digital Bank front page offered
 * (Database Demo, Dashboard, Financial Statement, Portfolio Dashboard, Process Flow, SV query pages, ...).
 * The static pages are served from the application itself at /demos/pages/{name}, so the directory works the
 * same on Tomcat, in Docker and when the application is started on its own.
 */
@Controller
public class WebDemoDirectoryController {

    /** Public file name -> template resource. Only the files listed here can be served. */
    private static final Map<String, String> PAGES = new LinkedHashMap<>();
    static {
        String[][] p = {
            { "login-demo.html", "login-demo.html" }, { "index-v1.html", "index-v1.html" }, { "index-v2.html", "index-v2.html" },
            { "query.html", "query.html" },
            { "guicardexample.html", "guicardexample-landing.html" },
            { "nestedtableexample1.html", "nestedtableexample1-landing.html" },
            { "nestedtableexample.html", "nestedtableexample-landing.html" },
            { "financedashboard.html", "financedashboard.html" }, { "health-dashboard.html", "health-dashboard.html" },
            { "flow-demo.html", "flow-demo.html" },
            { "sv-user-profile.html", "sv-user-profile.html" }, { "sv-user-profile.js", "sv-user-profile.js" },
            { "sv-profile.html", "sv-profile.html" }, { "sv-profile.js", "sv-profile.js" },
            { "button-progressbar.html", "button-progressbar.html" },
            { "styles.css", "styles.css" }, { "styles-v2.css", "styles-v2.css" },
        };
        for (String[] e : p) PAGES.put(e[0], e[1]);
        for (String n : new String[] { "about-submit", "activity", "business", "employees", "faceid", "loan-success", "loan",
                "payments", "pin", "revenue", "success", "website" }) {
            PAGES.put(n + ".html", n + ".html");
            PAGES.put(n + "-v2.html", n + "-v2.html");
        }
    }

    @GetMapping({ "/demos", "/demos/" })
    public String directory(Principal principal, Model model) {
        List<Map<String, String>> internal = new ArrayList<>();
        internal.add(item("Database Demo", "Back-end data tools: registered users, card holders and data-consistency reports read straight from the database.", "fa-database", "demo-database", "/demos/pages/query.html", false));
        internal.add(item("Secure Demo Portal", "Mobile-style sample screens: sign in, payments, loans, PIN entry and face ID.", "fa-lock", "demo-portal", "/demos/pages/login-demo.html", false));
        internal.add(item("Dashboard", "Card-based UI overview.", "fa-th-large", "demo-dashboard", "/demos/pages/guicardexample.html", false));
        internal.add(item("Financial Statement", "Detailed ledger and reporting with expandable nested tables.", "fa-table", "demo-statement", "/demos/pages/nestedtableexample1.html", false));
        internal.add(item("Portfolio Dashboard", "Advanced asset and wealth overview.", "fa-line-chart", "demo-portfolio", "/demos/pages/nestedtableexample.html", false));
        internal.add(item("Process Flow", "Process visualization of a payment flowing through systems.", "fa-sitemap", "demo-flow", "/demos/pages/flow-demo.html", false));
        internal.add(item("SV Query Directory", "Virtual Service SQL query example.", "fa-search", "demo-sv-directory", "/demos/pages/sv-user-profile.html", false));
        internal.add(item("SV Query Profile", "SQL profiling.", "fa-id-card-o", "demo-sv-profile", "/demos/pages/sv-profile.html", false));
        internal.add(item("Button Progress Bar", "Interactive UI component.", "fa-spinner", "demo-progress", "/demos/pages/button-progressbar.html", false));
        List<Map<String, String>> partner = new ArrayList<>();
        partner.add(item("Travel Website", "Partner integration: flight booking (BlazeDemo).", "fa-plane", "demo-blazedemo", "https://blazedemo.com", true));
        partner.add(item("Product Store", "Partner site: a small online product store (DEMOBLAZE).", "fa-shopping-cart", "demo-demoblaze", "https://www.demoblaze.com/index.html", true));
        model.addAttribute("internal", internal);
        model.addAttribute("partner", partner);
        model.addAttribute("signedIn", principal != null);
        model.addAttribute("pageTitle", "Demo Directory");
        return "portal/directory";
    }

    @GetMapping("/demos/pages/{name:.+}")
    public ResponseEntity<byte[]> page(@PathVariable String name, HttpServletRequest req) throws IOException {
        String res = PAGES.get(name);
        if (res == null) return ResponseEntity.notFound().build();
        ClassPathResource r = new ClassPathResource("templates/" + res);
        if (!r.exists()) return ResponseEntity.notFound().build();
        byte[] bytes;
        try (InputStream in = r.getInputStream()) { bytes = in.readAllBytes(); }
        MediaType type = MediaType.TEXT_HTML;
        if (name.endsWith(".js")) type = MediaType.parseMediaType("application/javascript");
        else if (name.endsWith(".css")) type = MediaType.parseMediaType("text/css");
        else {
            // These pages were written for Tomcat's ROOT webapp: send their "home" links back to the directory.
            String back = req.getContextPath() + "/demos";
            String s = new String(bytes, StandardCharsets.UTF_8)
                    .replace("href=\"/index.jsp\"", "href=\"" + back + "\"")
                    .replace("href='/index.jsp'", "href='" + back + "'")
                    .replace("location.href='index.jsp'", "location.href='" + back + "'")
                    .replace("location.href=\"index.jsp\"", "location.href=\"" + back + "\"");
            bytes = s.getBytes(StandardCharsets.UTF_8);
        }
        return ResponseEntity.ok().contentType(new MediaType(type, StandardCharsets.UTF_8))
                .cacheControl(CacheControl.noCache()).body(bytes);
    }

    private static Map<String, String> item(String title, String text, String icon, String id, String url, boolean external) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("title", title); m.put("text", text); m.put("icon", icon); m.put("id", id); m.put("url", url);
        m.put("external", external ? "1" : "");
        return m;
    }
}
