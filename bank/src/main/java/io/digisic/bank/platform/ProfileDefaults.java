package io.digisic.bank.platform;

import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import io.digisic.bank.model.UserProfile;
import io.digisic.bank.model.security.Users;

/**
 * Values taken from the signed-in user's profile to start forms with. A field opts in with
 * {@code .profile("fullName")} (or another key listed here); the person can still change the value.
 * Keys: fullName, firstName, lastName, email, dob, address (one line), street, city, region, postcode, country, phone.
 */
public final class ProfileDefaults {

    private ProfileDefaults() {}

    public static Map<String, String> of(Users user) {
        Map<String, String> m = new LinkedHashMap<>();
        UserProfile p = null;
        try { p = user == null ? null : user.getUserProfile(); } catch (RuntimeException ex) { /* profile not loadable: leave forms empty */ }
        if (p == null) return m;
        put(m, "firstName", p.getFirstName());
        put(m, "lastName", p.getLastName());
        put(m, "fullName", join(" ", p.getFirstName(), p.getLastName()));
        put(m, "email", p.getEmailAddress());
        if (p.getDob() != null) put(m, "dob", new SimpleDateFormat("yyyy-MM-dd").format(p.getDob()));
        put(m, "street", p.getAddress());
        put(m, "city", p.getLocality());
        put(m, "region", p.getRegion());
        put(m, "postcode", p.getPostalCode());
        put(m, "country", p.getCountry());
        put(m, "address", join(", ", p.getAddress(), p.getLocality(), join(" ", p.getRegion(), p.getPostalCode())));
        put(m, "phone", p.getMobilePhone() != null && !p.getMobilePhone().isBlank() ? p.getMobilePhone() : p.getHomePhone());
        return m;
    }

    /** Fills fields that opted in and have no value yet. Values already present (typed, or passed in the link) win. */
    public static void apply(Collection<EntityDef.Field> fields, Map<String, String> values, Map<String, String> profile) {
        for (EntityDef.Field f : fields) {
            if (f.profile == null) continue;
            String have = values.get(f.column);
            String from = profile.get(f.profile);
            if ((have == null || have.isBlank()) && from != null) values.put(f.column, from);
        }
    }

    private static void put(Map<String, String> m, String k, String v) { if (v != null && !v.isBlank()) m.put(k, v.trim()); }

    private static String join(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String s : parts) if (s != null && !s.isBlank()) { if (sb.length() > 0) sb.append(sep); sb.append(s.trim()); }
        return sb.toString();
    }
}
