package io.digisic.bank.platform;

import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tags every request with its vertical, records usage, and applies the administrator's fault injection
 * (extra latency / error rate) so performance and resilience demos can be driven from the admin console.
 * Runs inside the Spring Security chain so the signed-in user is known.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 50)
public class UsageFilter extends OncePerRequestFilter {

    private final VerticalRegistry registry;
    private final VerticalSettings settings;
    private final UsageService usage;

    public UsageFilter(VerticalRegistry registry, VerticalSettings settings, UsageService usage) {
        this.registry = registry;
        this.settings = settings;
        this.usage = usage;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String path = req.getRequestURI().substring(req.getContextPath().length());
        String vertical = PlatformPaths.resolve(path, registry);
        if (vertical == null || VerticalRegistry.PLATFORM.equals(vertical)) {
            chain.doFilter(req, res);
            return;
        }
        long t0 = System.nanoTime();
        int status = 500;
        try {
            VerticalSettings.Setting s = settings.get(vertical);
            if (s != null) {
                if (s.latencyMs > 0) sleepQuietly(s.latencyMs / 2 + ThreadLocalRandom.current().nextInt(s.latencyMs / 2 + 1));
                if (s.errorPct > 0 && ThreadLocalRandom.current().nextInt(100) < s.errorPct) {
                    status = 503;
                    res.setStatus(503);
                    res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    res.getWriter().write("{\"status\":503,\"error\":\"Service Unavailable\",\"message\":\"Injected failure (demo fault injection for vertical '" + vertical + "').\"}");
                    return;
                }
            }
            chain.doFilter(req, res);
            status = res.getStatus();
        } finally {
            Authentication a = SecurityContextHolder.getContext().getAuthentication();
            String user = (a == null || !a.isAuthenticated() || "anonymousUser".equals(a.getName())) ? null : a.getName();
            usage.request(vertical, path.startsWith("/api/") ? "API" : "WEB", req.getMethod(),
                    PlatformPaths.normalise(path), status, (System.nanoTime() - t0) / 1_000_000, user);
        }
    }

    private static void sleepQuietly(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
