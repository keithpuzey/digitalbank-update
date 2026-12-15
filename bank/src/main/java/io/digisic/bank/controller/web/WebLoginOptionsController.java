package io.digisic.bank.controller.web;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import io.digisic.bank.platform.VerticalRegistry;
import io.digisic.bank.security.RoleBasedLoginSuccessHandler;
import io.digisic.bank.security.VerticalLoginSupport;
import io.digisic.bank.service.AuditService;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Alternative sign-in styles for scripting and correlation demos: dynamic field names, a two-page login,
 * a login that pauses, a security question, an image code, a login inside an iframe, a login in a pop-up
 * window and HTTP Basic. Every flow signs the person in to the same Digital Bank account as the normal
 * login, and the normal login stays the default.
 */
@Controller
@RequestMapping("/login-options")
public class WebLoginOptionsController {

    private static final SecureRandom RND = new SecureRandom();
    private static final String ALPHA = "abcdefghijklmnopqrstuvwxyz0123456789";

    /** Security questions and their answers (demo values, shown on the options page). */
    private static final String[][] QUESTIONS = {
        {"What was the name of your first pet?", "rex"},
        {"In which city were you born?", "london"},
        {"What is your favourite colour?", "blue"},
    };

    @Autowired private AuthenticationManager authManager;
    @Autowired private AuditService auditService;
    @Autowired private VerticalRegistry verticalRegistry;

    private static final String LAB_VERTICAL = "lab.vertical";
    private static final String LAB_ROLE = "lab.role";

    private RoleBasedLoginSuccessHandler success;

    @PostConstruct
    void init() {
        success = new RoleBasedLoginSuccessHandler(auditService, new VerticalLoginSupport(verticalRegistry));
    }

    // ------------------------------------------------------------------ helpers

    private static String rand(int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) sb.append(ALPHA.charAt(RND.nextInt(ALPHA.length())));
        return sb.toString();
    }

    private Authentication check(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) return null;
        try {
            return authManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(username.trim(), password));
        } catch (AuthenticationException e) {
            auditService.record(username.trim(), AuditService.LOGIN_FAILURE, null, "Sign-in options: invalid credentials", false);
            return null;
        }
    }

    /** Puts the authenticated user in the HTTP session, exactly as the normal form login does. */
    private void establish(Authentication auth, HttpServletRequest req, HttpServletResponse res) {
        if (req.getSession(false) != null) req.changeSessionId();
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(auth);
        SecurityContextHolder.setContext(ctx);
        new HttpSessionSecurityContextRepository().saveContext(ctx, req, res);
    }

    private void signInAndGo(Authentication auth, HttpServletRequest req, HttpServletResponse res) throws Exception {
        establish(auth, req, res);
        land(auth, req, res);
    }

    /** Runs the normal landing logic; when the options were opened from a demo, the request carries that demo (and role) so the person stays in it. */
    private void land(Authentication auth, HttpServletRequest req, HttpServletResponse res) throws Exception {
        HttpSession s = req.getSession(false);
        final String vk = s == null ? null : (String) s.getAttribute(LAB_VERTICAL);
        final String role = s == null ? null : (String) s.getAttribute(LAB_ROLE);
        if (vk == null) { success.onAuthenticationSuccess(req, res, auth); return; }
        success.onAuthenticationSuccess(new jakarta.servlet.http.HttpServletRequestWrapper(req) {
            @Override public String getParameter(String name) {
                if ("vertical".equals(name)) return vk;
                if ("role".equals(name)) return role;
                return super.getParameter(name);
            }
        }, res, auth);
    }

    /** Remembers (or clears) the demo these options were opened from. */
    @ModelAttribute
    void rememberVertical(HttpServletRequest req, HttpSession session) {
        String path = req.getRequestURI().substring(req.getContextPath().length());
        String vk = req.getParameter("vertical");
        VerticalLoginSupport vs = new VerticalLoginSupport(verticalRegistry);
        String key = vs.fromParameter(req);
        if (key != null) {
            session.setAttribute(LAB_VERTICAL, key);
            String role = vs.roleFromParameter(req);
            if (role != null) session.setAttribute(LAB_ROLE, role); else session.removeAttribute(LAB_ROLE);
        } else if (vk == null && (path.equals("/login-options") || path.equals("/login-options/"))) {
            session.removeAttribute(LAB_VERTICAL);
            session.removeAttribute(LAB_ROLE);
        }
    }

    private static void redirect(HttpServletRequest req, HttpServletResponse res, String path) throws IOException {
        res.sendRedirect(req.getContextPath() + path);
    }

    private static Map<String, Object> flows(HttpSession s, String key) {
        @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) s.getAttribute(key);
        if (m == null) { m = new HashMap<>(); s.setAttribute(key, m); }
        if (m.size() > 20) m.clear();
        return m;
    }

    private String page(Model model, String mode, String title, String sub, String error) {
        model.addAttribute("mode", mode);
        model.addAttribute("title", title);
        model.addAttribute("sub", sub);
        model.addAttribute("error", error != null);
        return "loginlab/page";
    }

    private static String cookie(jakarta.servlet.http.HttpServletRequest req) {
        if (req.getCookies() != null) {
            for (jakarta.servlet.http.Cookie c : req.getCookies()) {
                if (io.digisic.bank.security.CorrelationCsrfFilter.MODE_COOKIE.equals(c.getName())) return c.getValue();
            }
        }
        return null;
    }

    /** Chooses one token per session (default) or a new token on every page, for this browser. */
    @GetMapping("/token-mode")
    public String tokenMode(@RequestParam String mode, jakarta.servlet.http.HttpServletRequest req,
            jakarta.servlet.http.HttpServletResponse res) {
        jakarta.servlet.http.Cookie c = new jakarta.servlet.http.Cookie(io.digisic.bank.security.CorrelationCsrfFilter.MODE_COOKIE,
                "page".equals(mode) ? "page" : "session");
        c.setPath(req.getContextPath().isEmpty() ? "/" : req.getContextPath());
        c.setMaxAge(60 * 60 * 24 * 365);
        c.setHttpOnly(true);
        c.setSecure(req.isSecure());
        res.addCookie(c);
        return "redirect:/login-options";
    }

    // ------------------------------------------------------------------ index

    @GetMapping({"", "/"})
    public String index(Model model, jakarta.servlet.http.HttpServletRequest req) {
        model.addAttribute("tokenPerPage", "page".equals(cookie(req)));
        model.addAttribute("questions", QUESTIONS);
        String vk = (String) req.getSession().getAttribute(LAB_VERTICAL);
        if (vk != null && verticalRegistry.get(vk) != null) {
            model.addAttribute("vName", verticalRegistry.get(vk).name);
            model.addAttribute("vKey", vk);
            model.addAttribute("vRole", req.getSession().getAttribute(LAB_ROLE));
        }
        return page(model, "index", "Sign-in options", "Different ways to sign in to Digital Bank, for scripting and correlation demos.", null);
    }

    /** Lands a person who signed in through a pop-up on the right page for their role. */
    @GetMapping("/continue")
    public void cont(HttpServletRequest req, HttpServletResponse res) throws Exception {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !a.isAuthenticated() || "anonymousUser".equals(a.getPrincipal())) { redirect(req, res, "/login"); return; }
        land(a, req, res);
    }

    // ------------------------------------------------------------------ dynamic field names

    @GetMapping("/dynamic")
    public String dynamic(HttpSession session, Model model, @RequestParam(required = false) String error) {
        String formId = rand(20), u = "u_" + rand(8), p = "p_" + rand(8);
        flows(session, "lab.dyn").put(formId, new String[]{u, p});
        model.addAttribute("formId", formId);
        model.addAttribute("uField", u);
        model.addAttribute("pField", p);
        return page(model, "dynamic", "Dynamic field names", "The user name and password fields get new names every time this page is shown.", error);
    }

    @PostMapping("/dynamic")
    public void dynamicPost(@RequestParam Map<String, String> form, HttpServletRequest req, HttpServletResponse res) throws Exception {
        Object names = flows(req.getSession(), "lab.dyn").remove(form.get("form_id"));
        if (names instanceof String[] n) {
            Authentication a = check(form.get(n[0]), form.get(n[1]));
            if (a != null) { signInAndGo(a, req, res); return; }
        }
        redirect(req, res, "/login-options/dynamic?error");
    }

    // ------------------------------------------------------------------ two pages

    @GetMapping("/steps")
    public String steps(Model model, @RequestParam(required = false) String error) {
        return page(model, "steps1", "Two-page sign-in", "Step 1 of 2: enter your user name.", error);
    }

    @PostMapping("/steps")
    public void stepsPost(@RequestParam String username, HttpServletRequest req, HttpServletResponse res) throws Exception {
        if (username == null || username.isBlank()) { redirect(req, res, "/login-options/steps?error"); return; }
        String flow = rand(24);
        flows(req.getSession(), "lab.steps").put(flow, username.trim());
        redirect(req, res, "/login-options/steps/password?flow=" + flow);
    }

    @GetMapping("/steps/password")
    public String stepsPassword(@RequestParam String flow, HttpSession session, Model model, @RequestParam(required = false) String error,
                                HttpServletRequest req, HttpServletResponse res) throws IOException {
        Object user = flows(session, "lab.steps").get(flow);
        if (user == null) { redirect(req, res, "/login-options/steps?error"); return null; }
        model.addAttribute("flow", flow);
        model.addAttribute("who", user);
        return page(model, "steps2", "Two-page sign-in", "Step 2 of 2: enter your password.", error);
    }

    @PostMapping("/steps/password")
    public void stepsPasswordPost(@RequestParam String flow, @RequestParam String password, HttpServletRequest req, HttpServletResponse res) throws Exception {
        Object user = flows(req.getSession(), "lab.steps").get(flow);
        Authentication a = user == null ? null : check(String.valueOf(user), password);
        if (a != null) { flows(req.getSession(), "lab.steps").remove(flow); signInAndGo(a, req, res); return; }
        redirect(req, res, user == null ? "/login-options/steps?error" : "/login-options/steps/password?error&flow=" + flow);
    }

    // ------------------------------------------------------------------ delayed

    @GetMapping("/delayed")
    public String delayed(Model model, @RequestParam(required = false) String error) {
        return page(model, "delayed", "Delayed sign-in", "Signing in pauses for a random 2 to 7 seconds before the answer comes back.", error);
    }

    @PostMapping("/delayed")
    public void delayedPost(@RequestParam String username, @RequestParam String password, HttpServletRequest req, HttpServletResponse res) throws Exception {
        try { Thread.sleep(2000 + RND.nextInt(5000)); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        Authentication a = check(username, password);
        if (a != null) { signInAndGo(a, req, res); return; }
        redirect(req, res, "/login-options/delayed?error");
    }

    // ------------------------------------------------------------------ security question

    @GetMapping("/questions")
    public String questions(Model model, @RequestParam(required = false) String error) {
        return page(model, "questions1", "Security question", "Enter your details, then answer a security question.", error);
    }

    @PostMapping("/questions")
    public void questionsPost(@RequestParam String username, @RequestParam String password, HttpServletRequest req, HttpServletResponse res) throws Exception {
        Authentication a = check(username, password);
        if (a == null) { redirect(req, res, "/login-options/questions?error"); return; }
        HttpSession s = req.getSession();
        s.setAttribute("lab.pending", a);
        s.setAttribute("lab.q", RND.nextInt(QUESTIONS.length));
        redirect(req, res, "/login-options/questions/challenge");
    }

    @GetMapping("/questions/challenge")
    public String challenge(HttpSession session, Model model, @RequestParam(required = false) String error,
                            HttpServletRequest req, HttpServletResponse res) throws IOException {
        if (session.getAttribute("lab.pending") == null) { redirect(req, res, "/login-options/questions"); return null; }
        int q = (Integer) session.getAttribute("lab.q");
        model.addAttribute("question", QUESTIONS[q][0]);
        model.addAttribute("qid", "q" + q);
        return page(model, "questions2", "Security question", "Answer the question to finish signing in.", error);
    }

    @PostMapping("/questions/challenge")
    public void challengePost(@RequestParam String answer, HttpServletRequest req, HttpServletResponse res) throws Exception {
        HttpSession s = req.getSession();
        Authentication a = (Authentication) s.getAttribute("lab.pending");
        Integer q = (Integer) s.getAttribute("lab.q");
        if (a == null || q == null) { redirect(req, res, "/login-options/questions"); return; }
        if (answer != null && answer.trim().equalsIgnoreCase(QUESTIONS[q][1])) {
            s.removeAttribute("lab.pending"); s.removeAttribute("lab.q");
            signInAndGo(a, req, res);
            return;
        }
        // a wrong answer asks a different question next time
        s.setAttribute("lab.q", RND.nextInt(QUESTIONS.length));
        redirect(req, res, "/login-options/questions/challenge?error");
    }

    // ------------------------------------------------------------------ image code

    @GetMapping("/captcha")
    public String captcha(Model model, @RequestParam(required = false) String error) {
        return page(model, "captcha", "Image code", "Type the five digits shown in the picture.", error);
    }

    @GetMapping(value = "/captcha/image", produces = MediaType.IMAGE_PNG_VALUE)
    @ResponseBody
    public ResponseEntity<byte[]> captchaImage(HttpSession session) throws IOException {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 5; i++) code.append(RND.nextInt(10));
        session.setAttribute("lab.captcha", code.toString());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(Captcha.render(code.toString()), "png", out);
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").contentType(MediaType.IMAGE_PNG).body(out.toByteArray());
    }

    @PostMapping("/captcha")
    public void captchaPost(@RequestParam String username, @RequestParam String password, @RequestParam String captcha,
                            HttpServletRequest req, HttpServletResponse res) throws Exception {
        HttpSession s = req.getSession();
        Object code = s.getAttribute("lab.captcha");
        s.removeAttribute("lab.captcha");
        if (code != null && code.equals(captcha == null ? "" : captcha.trim())) {
            Authentication a = check(username, password);
            if (a != null) { signInAndGo(a, req, res); return; }
        }
        redirect(req, res, "/login-options/captcha?error");
    }

    // ------------------------------------------------------------------ iframe and pop-up

    @GetMapping("/iframe")
    public String iframe(Model model) {
        return page(model, "iframe", "Sign-in inside an iframe", "The form below lives in an iframe on this page.", null);
    }

    @GetMapping("/iframe/form")
    public String iframeForm(Model model, @RequestParam(required = false) String error) {
        model.addAttribute("target", "_top");
        model.addAttribute("action", "/login-options/iframe/form");
        return page(model, "bare", "Sign in", null, error);
    }

    @PostMapping("/iframe/form")
    public void iframePost(@RequestParam String username, @RequestParam String password, HttpServletRequest req, HttpServletResponse res) throws Exception {
        Authentication a = check(username, password);
        if (a != null) { signInAndGo(a, req, res); return; }
        redirect(req, res, "/login-options/iframe/form?error");
    }

    @GetMapping("/popup")
    public String popup(Model model) {
        return page(model, "popup", "Sign-in in a new window", "The sign-in form opens in a pop-up window and the main page continues when it closes.", null);
    }

    @GetMapping("/popup/form")
    public String popupForm(Model model, @RequestParam(required = false) String error) {
        model.addAttribute("target", "_self");
        model.addAttribute("action", "/login-options/popup/form");
        return page(model, "bare", "Sign in", null, error);
    }

    @PostMapping(value = "/popup/form", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String popupPost(@RequestParam String username, @RequestParam String password, HttpServletRequest req, HttpServletResponse res) throws Exception {
        Authentication a = check(username, password);
        if (a == null) { redirect(req, res, "/login-options/popup/form?error"); return null; }
        establish(a, req, res);
        String next = req.getContextPath() + "/login-options/continue";
        return "<!DOCTYPE html><html><body style=\"font-family:sans-serif;padding:24px\">Signed in. This window will close."
             + "<script>try{window.opener.location.href='" + next + "';window.close();}catch(e){window.location.href='" + next + "';}</script></body></html>";
    }

    // ------------------------------------------------------------------ HTTP Basic

    @GetMapping("/basic")
    public String basic(Model model) {
        return page(model, "basic", "HTTP Basic authentication", "The server asks for credentials with a 401 and a WWW-Authenticate header.", null);
    }

    private Authentication basicAuth(HttpServletRequest req) {
        String h = req.getHeader(HttpHeaders.AUTHORIZATION);
        if (h == null || !h.regionMatches(true, 0, "Basic ", 0, 6)) return null;
        try {
            String[] up = new String(Base64.getDecoder().decode(h.substring(6).trim()), StandardCharsets.UTF_8).split(":", 2);
            return up.length == 2 ? check(up[0], up[1]) : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Browser page protected by Basic: a valid header signs the person in and continues to the app. */
    @GetMapping("/basic/secure")
    public void basicSecure(HttpServletRequest req, HttpServletResponse res) throws Exception {
        Authentication a = basicAuth(req);
        if (a == null) {
            res.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"Digital Bank\", charset=\"UTF-8\"");
            res.sendError(HttpStatus.UNAUTHORIZED.value(), "Authentication required.");
            return;
        }
        signInAndGo(a, req, res);
    }

    /** JSON endpoint protected by Basic; no session is created. */
    @GetMapping(value = "/basic/api", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> basicApi(HttpServletRequest req) {
        Authentication a = basicAuth(req);
        if (a == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"Digital Bank\", charset=\"UTF-8\"")
                    .body("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Basic authentication required.\"}");
        }
        List<String> roles = a.getAuthorities().stream().map(x -> x.getAuthority()).toList();
        return ResponseEntity.ok("{\"authenticated\":true,\"user\":\"" + a.getName().replace("\"", "") + "\",\"roles\":" + toJson(roles) + "}");
    }

    private static String toJson(List<String> l) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < l.size(); i++) sb.append(i > 0 ? "," : "").append('"').append(l.get(i)).append('"');
        return sb.append(']').toString();
    }

    // ------------------------------------------------------------------ image code drawing (no fonts needed)

    static final class Captcha {
        private static final String[][] GLYPHS = {
            {"01110","10001","10011","10101","11001","10001","01110"},
            {"00100","01100","00100","00100","00100","00100","01110"},
            {"01110","10001","00001","00010","00100","01000","11111"},
            {"11110","00001","00001","01110","00001","00001","11110"},
            {"00010","00110","01010","10010","11111","00010","00010"},
            {"11111","10000","11110","00001","00001","10001","01110"},
            {"00110","01000","10000","11110","10001","10001","01110"},
            {"11111","00001","00010","00100","01000","01000","01000"},
            {"01110","10001","10001","01110","10001","10001","01110"},
            {"01110","10001","10001","01111","00001","00010","01100"},
        };

        static BufferedImage render(String code) {
            int cell = 5, gw = 5 * cell, gh = 7 * cell, gap = 12, w = code.length() * (gw + gap) + gap, h = gh + 30;
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) img.setRGB(x, y, 0xF3F5F9);
            // background noise lines
            for (int i = 0; i < 5; i++) line(img, RND.nextInt(w), RND.nextInt(h), RND.nextInt(w), RND.nextInt(h), 0xB8C1D1 + RND.nextInt(0x202020));
            for (int i = 0; i < code.length(); i++) {
                String[] g = GLYPHS[code.charAt(i) - '0'];
                int ox = gap + i * (gw + gap) + RND.nextInt(5) - 2, oy = 14 + RND.nextInt(9) - 4;
                int colour = (20 + RND.nextInt(80)) << 16 | (20 + RND.nextInt(80)) << 8 | (80 + RND.nextInt(120));
                for (int r = 0; r < 7; r++) for (int c = 0; c < 5; c++) {
                    if (g[r].charAt(c) != '1') continue;
                    int skew = (r - 3) * (i % 2 == 0 ? 1 : -1) / 2;
                    for (int dy = 0; dy < cell; dy++) for (int dx = 0; dx < cell; dx++) {
                        int px = ox + c * cell + dx + skew, py = oy + r * cell + dy;
                        if (px >= 0 && px < w && py >= 0 && py < h) img.setRGB(px, py, colour);
                    }
                }
            }
            for (int i = 0; i < 2; i++) line(img, 0, RND.nextInt(h), w - 1, RND.nextInt(h), 0x9AA6BD);
            for (int i = 0; i < 120; i++) img.setRGB(RND.nextInt(w), RND.nextInt(h), RND.nextInt(0xFFFFFF));
            return img;
        }

        private static void line(BufferedImage img, int x0, int y0, int x1, int y1, int rgb) {
            int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)); if (steps == 0) return;
            for (int s = 0; s <= steps; s++) {
                int x = x0 + (x1 - x0) * s / steps, y = y0 + (y1 - y0) * s / steps;
                if (x >= 0 && x < img.getWidth() && y >= 0 && y < img.getHeight()) img.setRGB(x, y, rgb & 0xFFFFFF);
            }
        }
    }
}
