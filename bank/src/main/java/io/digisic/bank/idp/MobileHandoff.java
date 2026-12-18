package io.digisic.bank.idp;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/** One-time codes that hand a web sign-in (in the mobile app's web view) over to the app, which swaps the code for a bank token. */
@Component
public class MobileHandoff {
    public static final String SESSION_FLAG = "mobile.app";
    private record Entry(String username, long created) {}
    private final Map<String, Entry> codes = new ConcurrentHashMap<>();

    public String issue(String username) {
        long old = System.currentTimeMillis() - 120_000L;
        codes.values().removeIf(e -> e.created < old);
        String code = IdpService.random(24);
        codes.put(code, new Entry(username, System.currentTimeMillis()));
        return code;
    }

    /** Single use; returns the user name or null if the code is unknown or older than 60 seconds. */
    public String redeem(String code) {
        Entry e = code == null ? null : codes.remove(code);
        return e == null || System.currentTimeMillis() - e.created > 60_000L ? null : e.username;
    }
}
