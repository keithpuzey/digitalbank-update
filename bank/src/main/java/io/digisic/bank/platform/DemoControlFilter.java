package io.digisic.bank.platform;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;

/**
 * Applies the demo controls to the demo web pages and API: a limit on requests in flight, UI drift (the ids of buttons,
 * links and fields change) and visual defects (extra CSS). Does nothing at all unless a control is switched on.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 60)
public class DemoControlFilter extends OncePerRequestFilter {

    private static final Pattern ID_TAG = Pattern.compile("(<(?:a|button|input|select|textarea)\\b[^>]*?\\sid=\")([^\"]+)(\")");
    private static final Pattern LABEL_FOR = Pattern.compile("(\\sfor=\")([^\"]+)(\")");

    private final DemoControls controls;
    private final VerticalRegistry registry;
    private final UserDemoControls userControls;
    private final ConcurrentHashMap<String, AtomicInteger> inflight = new ConcurrentHashMap<>();

    public DemoControlFilter(DemoControls controls, VerticalRegistry registry, UserDemoControls userControls) {
        this.controls = controls; this.registry = registry; this.userControls = userControls;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        if (!controls.anyActive() && !userControls.anyActive()) { chain.doFilter(req, res); return; }
        String path = req.getRequestURI().substring(req.getContextPath().length());
        String vk = PlatformPaths.resolve(path, registry);
        if (vk == null || VerticalRegistry.PLATFORM.equals(vk) || VerticalRegistry.FINANCIAL.equals(vk)) { chain.doFilter(req, res); return; }
        DemoControls.Control c = controls.get(vk);
        if (userControls.anyActive()) {
            org.springframework.security.core.Authentication a = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            String me = (a == null || !a.isAuthenticated() || "anonymousUser".equals(a.getName())) ? null : a.getName();
            UserDemoControls.Entry mine = userControls.effective(me, vk);
            if (mine != null && (mine.drift || !mine.defects.isEmpty())) {
                // Combine the platform-wide controls with this user's own; the result applies to this request only.
                DemoControls.Control m = new DemoControls.Control();
                m.capacity = c.capacity; m.drift = c.drift || mine.drift;
                m.defects.addAll(c.defects); m.defects.addAll(mine.defects);
                m.updatedAt = mine.drift && !c.drift ? mine.updatedAt : c.updatedAt;
                c = m;
            }
        }
        if (!c.isActive()) { chain.doFilter(req, res); return; }

        AtomicInteger n = inflight.computeIfAbsent(vk, k -> new AtomicInteger());
        boolean counted = false;
        try {
            if (c.capacity > 0) {
                counted = true;
                if (n.incrementAndGet() > c.capacity) {
                    res.setStatus(503);
                    res.setHeader("Retry-After", "5");
                    if (path.startsWith("/api/")) {
                        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                        res.getWriter().write("{\"status\":503,\"error\":\"Service Unavailable\",\"message\":\"This demo is at capacity (" + c.capacity + " requests at once). Try again shortly.\"}");
                    } else {
                        res.setContentType("text/html;charset=UTF-8");
                        res.getWriter().write("<!DOCTYPE html><html><body style=\"font-family:sans-serif;margin:12vh auto;max-width:520px\"><h2>We are very busy</h2>"
                                + "<p>This demo is at capacity right now. Please try again in a few seconds.</p></body></html>");
                    }
                    return;
                }
            }
            boolean rewrite = (c.drift || !c.defects.isEmpty()) && path.startsWith("/v/");
            if (!rewrite) { chain.doFilter(req, res); return; }
            Buffered wrapped = new Buffered(res);
            chain.doFilter(req, wrapped);
            wrapped.finish(c);
        } finally {
            if (counted) n.decrementAndGet();
        }
    }

    // ---------------------------------------------------------------------------------------------- html rewriting

    static String drift(String html, String token) {
        Set<String> changed = ConcurrentHashMap.newKeySet();
        Matcher m = ID_TAG.matcher(html);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String id = m.group(2);
            if (id.startsWith("trip-") || id.contains("-" + token)) { m.appendReplacement(sb, Matcher.quoteReplacement(m.group())); continue; }
            changed.add(id);
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1) + id + "-" + token + m.group(3)));
        }
        m.appendTail(sb);
        Matcher f = LABEL_FOR.matcher(sb.toString());
        StringBuilder out = new StringBuilder();
        while (f.find()) {
            String target = f.group(2);
            f.appendReplacement(out, Matcher.quoteReplacement(changed.contains(target) ? f.group(1) + target + "-" + token + f.group(3) : f.group()));
        }
        f.appendTail(out);
        return out.toString();
    }

    static String defects(String html, Set<String> defects) {
        StringBuilder css = new StringBuilder("<style id=\"demo-defects\">");
        if (defects.contains("misaligned")) css.append(".btn, a.btn, button[type=submit] { position: relative !important; top: 8px !important; left: -10px !important; }");
        if (defects.contains("truncated")) css.append("h1, h2, h3, h4, .card-title, .vt-title { max-width: 12ch !important; overflow: hidden !important; white-space: nowrap !important; text-overflow: clip !important; }");
        if (defects.contains("overlap")) css.append(".vt-kpis, .vt-hero, .breadcrumbs { position: relative !important; margin-top: -34px !important; z-index: 5 !important; }");
        if (defects.contains("colour")) css.append(".btn, .badge, .vt-pill { background: #ffd400 !important; color: #fff3a0 !important; border-color: #ffd400 !important; }");
        css.append("</style>");
        int i = html.toLowerCase().lastIndexOf("</head>");
        return i < 0 ? html : html.substring(0, i) + css + html.substring(i);
    }

    private static final class Buffered extends HttpServletResponseWrapper {
        private final ByteArrayOutputStream buf = new ByteArrayOutputStream();
        private PrintWriter writer;
        private ServletOutputStream stream;

        Buffered(HttpServletResponse r) { super(r); }

        @Override public ServletOutputStream getOutputStream() {
            if (stream == null) stream = new ServletOutputStream() {
                @Override public boolean isReady() { return true; }
                @Override public void setWriteListener(WriteListener l) { }
                @Override public void write(int b) { buf.write(b); }
                @Override public void write(byte[] b, int off, int len) { buf.write(b, off, len); }
            };
            return stream;
        }

        @Override public PrintWriter getWriter() {
            if (writer == null) writer = new PrintWriter(new OutputStreamWriter(buf, StandardCharsets.UTF_8));
            return writer;
        }

        @Override public void setContentLength(int len) { }
        @Override public void setContentLengthLong(long len) { }
        @Override public void flushBuffer() { }

        void finish(DemoControls.Control c) throws IOException {
            if (writer != null) writer.flush();
            byte[] body = buf.toByteArray();
            String ct = getContentType();
            if (ct != null && ct.toLowerCase().contains("text/html") && getStatus() == 200 && body.length > 0) {
                String html = new String(body, StandardCharsets.UTF_8);
                if (c.drift) html = drift(html, c.token());
                if (!c.defects.isEmpty()) html = defects(html, c.defects);
                body = html.getBytes(StandardCharsets.UTF_8);
            }
            HttpServletResponse real = (HttpServletResponse) getResponse();
            real.setContentLength(body.length);
            real.getOutputStream().write(body);
        }
    }
}
