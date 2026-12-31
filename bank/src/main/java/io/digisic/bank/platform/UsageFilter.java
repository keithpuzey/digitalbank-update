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
    private final UserDemoControls userControls;
    private final io.digisic.bank.service.GeoLocationService geo;

    public UsageFilter(VerticalRegistry registry, VerticalSettings settings, UsageService usage, UserDemoControls userControls,
                       io.digisic.bank.service.GeoLocationService geo) {
        this.registry = registry;
        this.settings = settings;
        this.usage = usage;
        this.userControls = userControls;
        this.geo = geo;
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
            VerticalDef vd = registry.get(vertical);
            if (vd != null && !vd.builtIn && userControls.anyActive()) {
                Authentication ua = SecurityContextHolder.getContext().getAuthentication();
                String me = (ua == null || !ua.isAuthenticated() || "anonymousUser".equals(ua.getName())) ? null : ua.getName();
                UserDemoControls.Entry mine = userControls.effective(me, vertical);
                if (mine != null) {
                    if (mine.latencyMs > 0) sleepQuietly(mine.latencyMs / 2 + ThreadLocalRandom.current().nextInt(mine.latencyMs / 2 + 1));
                    if (mine.errorPct > 0 && ThreadLocalRandom.current().nextInt(100) < mine.errorPct) {
                        status = 503;
                        res.setStatus(503);
                        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                        res.getWriter().write("{\"status\":503,\"error\":\"Service Unavailable\",\"message\":\"Injected failure from your own demo settings (My demo).\"}");
                        return;
                    }
                }
            }
            chain.doFilter(req, res);
            status = res.getStatus();
        } finally {
            Authentication a = SecurityContextHolder.getContext().getAuthentication();
            String user = (a == null || !a.isAuthenticated() || "anonymousUser".equals(a.getName())) ? null : a.getName();
            usage.request(vertical, path.startsWith("/api/") ? "API" : "WEB", req.getMethod(),
                    PlatformPaths.normalise(path), status, (System.nanoTime() - t0) / 1_000_000, user);
            if (user != null) usage.visit(vertical, user, geo.clientIp(req), path.startsWith("/api/") ? "API" : "WEB");
        }
    }

    private static void sleepQuietly(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
