package io.digisic.bank.platform;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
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
 * Look-and-accessibility scenario flags. For a signed-in user who has switched flags on (My demo, or the API), the demo
 * web pages (/v/...) are rewritten on the way out: good variants such as high contrast, large text, dark mode and
 * right-to-left, and deliberate accessibility defects such as missing labels or alt text. Nothing else is touched, and
 * the filter does nothing at all for users without a flag.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 59)
public class UiFlagsFilter extends OncePerRequestFilter {

    private static final Pattern LABEL = Pattern.compile("(?is)<label\\b[^>]*>.*?</label>");
    private static final Pattern IMG_ALT = Pattern.compile("(?i)(<img\\b[^>]*?)\\salt=\"[^\"]*\"");
    private static final Pattern H2_OPEN = Pattern.compile("(?i)<h2\\b");
    private static final Pattern H2_CLOSE = Pattern.compile("(?i)</h2>");
    private static final Pattern HTML_TAG = Pattern.compile("(?i)<html\\b[^>]*>");
    private static final Pattern LANG_ATTR = Pattern.compile("(?i)\\s(?:xml:)?lang=\"[^\"]*\"");

    @Autowired private DemoFlags flags;
    @Autowired private VerticalRegistry registry;

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        String me = (a == null || !a.isAuthenticated() || "anonymousUser".equals(a.getName())) ? null : a.getName();
        if (me == null || !flags.anyUi(me)) { chain.doFilter(req, res); return; }
        String path = req.getRequestURI().substring(req.getContextPath().length());
        if (!path.startsWith("/v/")) { chain.doFilter(req, res); return; }
        String vk = PlatformPaths.resolve(path, registry);
        if (vk == null || VerticalRegistry.PLATFORM.equals(vk) || VerticalRegistry.FINANCIAL.equals(vk) || "policy".equals(vk)) { chain.doFilter(req, res); return; }
        Buffered wrapped = new Buffered(res);
        chain.doFilter(req, wrapped);
        wrapped.finish(me);
    }

    private boolean on(String user, String key) { return flags.isOn(user, DemoFlags.UI_KEY, key); }

    String rewrite(String html, String u) {
        StringBuilder css = new StringBuilder();
        if (on(u, "high-contrast")) { String r = ":root:root:root:root:root:root:root ";   // repeated :root raises specificity above the pages' own styles
            css.append(":root:root:root:root:root:root:root, :root:root:root:root:root:root:root body, " + r + "*, " + r + "*::before, " + r + "*::after { background-color:#000 !important; background-image:none !important; color:#fff !important; border-color:#fff !important; box-shadow:none !important; text-shadow:none !important; opacity:1 !important; filter:none !important; mix-blend-mode:normal !important; }"
                + r + "a, " + r + "a *, " + r + "a:link, " + r + "a:visited, " + r + "a:hover, " + r + "a:active { color:#ffe600 !important; text-decoration:underline !important; } " + r + ".btn, " + r + "button, " + r + "input, " + r + "select, " + r + "textarea { border:2px solid #fff !important; } "
                + r + "svg, " + r + "i, " + r + ".fa { color:#fff !important; fill:#fff !important; }"); }
        // Dark mode inverts the whole page and turns pictures back, so every vertical gets a readable dark theme.
        if (on(u, "dark-mode")) css.append("html { filter: invert(1) hue-rotate(180deg) !important; background:#fff; } img, video, picture, canvas, iframe, [style*=\"background-image\"] { filter: invert(1) hue-rotate(180deg) !important; }");
        if (on(u, "large-text")) css.append("html { font-size: 125% !important; } body, p, li, td, th, label, input, select, textarea, button, a { font-size: 1.25em !important; line-height: 1.5 !important; }");
        if (on(u, "reduced-motion")) css.append("*, *::before, *::after { animation: none !important; transition: none !important; scroll-behavior: auto !important; }");
        if (on(u, "strong-focus")) css.append("a:focus, button:focus, input:focus, select:focus, textarea:focus, [tabindex]:focus { outline: 4px solid #ff8c00 !important; outline-offset: 2px !important; }");
        if (on(u, "compact")) css.append(".btn, button, input, select, textarea { padding: 3px 8px !important; } .card, .vt-card, section { padding: 8px !important; margin-bottom: 6px !important; } p, li { margin: 2px 0 !important; } h1, h2, h3 { margin: 6px 0 !important; }");
        if (on(u, "low-contrast")) css.append("body, p, td, th, li, label, span, small, .text-muted, h1, h2, h3, h4 { color:#bdbdbd !important; } body, .card, .vt-card { background:#fff !important; }");
        if (on(u, "no-focus")) css.append("*:focus { outline: none !important; box-shadow: none !important; }");
        if (on(u, "small-targets")) css.append("a, button, .btn, input[type=submit], input[type=checkbox], input[type=radio], select { font-size: 9px !important; padding: 0 2px !important; min-height: 0 !important; min-width: 0 !important; line-height: 1 !important; }"
                + " input[type=checkbox], input[type=radio] { width: 9px !important; height: 9px !important; }");
        if (on(u, "rtl")) css.append("body { direction: rtl; text-align: right; }");

        if (on(u, "no-labels")) html = LABEL.matcher(html).replaceAll("");
        if (on(u, "no-alt")) { String prev; do { prev = html; html = IMG_ALT.matcher(html).replaceAll("$1"); } while (!html.equals(prev)); }
        if (on(u, "heading-order")) { html = H2_OPEN.matcher(html).replaceAll("<h5"); html = H2_CLOSE.matcher(html).replaceAll("</h5>"); }
        if (on(u, "no-lang") || on(u, "rtl")) {
            java.util.regex.Matcher m = HTML_TAG.matcher(html);
            if (m.find()) {
                String tag = m.group();
                if (on(u, "no-lang")) tag = LANG_ATTR.matcher(tag).replaceAll("");
                if (on(u, "rtl") && !tag.toLowerCase().contains(" dir=")) tag = tag.substring(0, tag.length() - 1) + " dir=\"rtl\">";
                html = html.substring(0, m.start()) + tag + html.substring(m.end());
            }
        }
        if (css.length() > 0) {
            String style = "<style id=\"demo-ui-flags\">" + css + "</style>";
            int i = html.toLowerCase().lastIndexOf("</head>");
            html = i < 0 ? style + html : html.substring(0, i) + style + html.substring(i);
        }
        if (on(u, "keyboard-trap")) {
            String script = "<script id=\"demo-ui-trap\">document.addEventListener('keydown',function(e){if(e.key==='Tab'){var f=document.querySelector('input:not([type=hidden]),select,textarea,button');if(f){e.preventDefault();f.focus();}}});</script>";
            int i = html.toLowerCase().lastIndexOf("</body>");
            html = i < 0 ? html + script : html.substring(0, i) + script + html.substring(i);
        }
        return html;
    }

    private final class Buffered extends HttpServletResponseWrapper {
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

        void finish(String user) throws IOException {
            if (writer != null) writer.flush();
            byte[] body = buf.toByteArray();
            String ct = getContentType();
            if (ct != null && ct.toLowerCase().contains("text/html") && getStatus() == 200 && body.length > 0)
                body = rewrite(new String(body, StandardCharsets.UTF_8), user).getBytes(StandardCharsets.UTF_8);
            HttpServletResponse real = (HttpServletResponse) getResponse();
            real.setContentLength(body.length);
            real.getOutputStream().write(body);
        }
    }
}
