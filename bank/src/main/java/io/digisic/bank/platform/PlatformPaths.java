package io.digisic.bank.platform;

/** Maps a request path (relative to the context path) to the vertical that serves it. */
public final class PlatformPaths {

    private static final String[] IGNORED = { "/css/", "/js/", "/images/", "/fonts/", "/scss/", "/webjars/", "/favicon.ico",
            "/error", "/h2-console", "/actuator", "/swagger-ui", "/v3/api-docs" };

    private PlatformPaths() {}

    /** @return vertical key, {@link VerticalRegistry#PLATFORM} for the admin console, or null if the request is not tracked. */
    public static String resolve(String path, VerticalRegistry registry) {
        for (String p : IGNORED) if (path.startsWith(p)) return null;
        if (path.startsWith("/admin/platform")) return VerticalRegistry.PLATFORM;
        if (path.equals("/") || path.equals("/demo") || path.equals("/demo/")) return null; // the portal itself is not a demo
        String key = segment(path, "/v/");
        if (key == null) key = segment(path, "/demo/");
        if (key == null) key = segment(path, "/api/v1/verticals/");
        if (key == null && (path.equals("/policy") || path.startsWith("/policy/"))) key = "policy";
        if (key != null) return registry.exists(key) ? key : null;
        return VerticalRegistry.FINANCIAL;
    }

    private static String segment(String path, String prefix) {
        if (!path.startsWith(prefix)) return null;
        String rest = path.substring(prefix.length());
        int slash = rest.indexOf('/');
        return slash < 0 ? rest : rest.substring(0, slash);
    }

    /** /v/retail/product/42 -> /v/retail/product/{id} so endpoints aggregate. */
    public static String normalise(String path) {
        String p = path.replaceAll("/\\d+", "/{id}");
        return p.length() > 160 ? p.substring(0, 160) : p;
    }
}
