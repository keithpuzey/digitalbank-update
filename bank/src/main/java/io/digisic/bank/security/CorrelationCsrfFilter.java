package io.digisic.bank.security;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import jakarta.servlet.http.Cookie;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import io.digisic.bank.feature.FeatureFlagService;

/**
 * "Correlation mode": CSRF protection that is only active for signed-in users who have switched the
 * Correlation mode feature on (avatar menu). When it is off nothing changes: no token is issued and
 * no token is checked. When it is on, every form carries a hidden _csrf field. By default the value is the same for the whole
 * session; with the csrf-mode=page cookie (set on the sign-in options page) it is different on every page view (masked token), and a POST without a valid value is rejected with 403,
 * so a recorded script only replays correctly once the token is correlated.
 *
 * The sign-in form can be covered too, with io.digisic.correlation.login-csrf=true (applies to everyone).
 */
public class CorrelationCsrfFilter extends OncePerRequestFilter {

    public static final String FEATURE_KEY = "correlation-mode";

    /** Cookie set from the sign-in options page: value "page" gives a different token on every page. */
    public static final String MODE_COOKIE = "csrf-mode";

    private final CsrfFilter csrf;       // one token per session (default)
    private final CsrfFilter csrfPage;   // a different (masked) token on every page view
    private final FeatureFlagService flags;
    private final boolean loginCsrf;
    private final boolean protectBackOffice;

    public CorrelationCsrfFilter(FeatureFlagService flags, boolean loginCsrf) { this(flags, loginCsrf, false); }

    /** protectBackOffice: always check the token on state-changing requests to /admin, /my-demo and /notify-admin, whatever the Correlation mode setting. */
    public CorrelationCsrfFilter(FeatureFlagService flags, boolean loginCsrf, boolean protectBackOffice) {
        this.flags = flags;
        this.loginCsrf = loginCsrf;
        this.protectBackOffice = protectBackOffice;
        this.csrf = new CsrfFilter(new HttpSessionCsrfTokenRepository());
        this.csrf.setRequestHandler(new CsrfTokenRequestAttributeHandler());
        this.csrf.setAccessDeniedHandler(denied());
        this.csrfPage = new CsrfFilter(new HttpSessionCsrfTokenRepository());
        this.csrfPage.setRequestHandler(new XorCsrfTokenRequestAttributeHandler());
        this.csrfPage.setAccessDeniedHandler(denied());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        if (active(req)) {
            (perPage(req) ? csrfPage : csrf).doFilter(req, res, chain);
        } else {
            chain.doFilter(req, res);
        }
    }

    private static boolean perPage(HttpServletRequest req) {
        Cookie[] cs = req.getCookies();
        if (cs != null) {
            for (Cookie c : cs) {
                if (MODE_COOKIE.equals(c.getName())) return "page".equals(c.getValue());
            }
        }
        return false;
    }

    private boolean active(HttpServletRequest req) {
        String path = req.getServletPath();
        if (path == null) path = "";
        if (isStatic(path) || path.startsWith("/api/")
                || path.startsWith("/user/features/") || path.equals("/notifications/read-all")) {
            return false;
        }
        if (protectBackOffice && (isUnder(path, "/admin") || isUnder(path, "/my-demo") || isUnder(path, "/notify-admin"))) return true;
        if (loginCsrf && (path.equals("/login") || path.matches("/v/[^/]+/login"))) return true;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) return false;
        try {
            return flags.isEnabled(auth.getName(), FEATURE_KEY);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean isUnder(String path, String base) { return path.equals(base) || path.startsWith(base + "/"); }

    private static boolean isStatic(String p) {
        return p.startsWith("/css/") || p.startsWith("/js/") || p.startsWith("/images/") || p.startsWith("/img/")
                || p.startsWith("/fonts/") || p.startsWith("/webjars/") || p.startsWith("/scss/") || p.equals("/favicon.ico");
    }

    private static AccessDeniedHandler denied() {
        return (request, response, ex) -> {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            String accept = request.getHeader("Accept");
            if (accept != null && accept.contains("json") && !accept.contains("html")) {
                response.setContentType("application/json");
                response.getWriter().write("{\"status\":403,\"error\":\"Forbidden\",\"message\":\"Invalid or missing CSRF token.\"}");
            } else {
                response.setContentType("text/html;charset=UTF-8");
                response.getWriter().write("<!DOCTYPE html><html><head><title>403</title></head><body style=\"font-family:sans-serif;padding:40px\">"
                        + "<h2>403 - Invalid or missing CSRF token</h2>"
                        + "<p>The form was submitted without the token issued for this page. "
                        + "Correlation mode is on, so every form carries a <code>_csrf</code> value that has to be sent back.</p>"
                        + "</body></html>");
            }
        };
    }
}
