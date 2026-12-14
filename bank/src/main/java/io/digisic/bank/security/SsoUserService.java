package io.digisic.bank.security;

import java.security.SecureRandom;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import io.digisic.bank.model.UserProfile;
import io.digisic.bank.model.security.Role;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.UserService;

/** Maps a Keycloak identity onto a local Digital Bank user, creating one the first time the person signs in. */
@Service
public class SsoUserService {

    private static final Logger LOG = LoggerFactory.getLogger(SsoUserService.class);
    private static final SecureRandom RND = new SecureRandom();

    @Autowired private UserService userService;
    @Autowired private SsoProperties props;

    /** claims: the merged ID token / userinfo claims. Throws IllegalArgumentException when the identity cannot be used. */
    public Users resolve(Map<String, Object> claims) {
        String email = str(claims.get("email"));
        if (email.isBlank()) email = str(claims.get("preferred_username"));
        if (!email.matches(io.digisic.bank.util.Patterns.USER_EMAIL))
            throw new IllegalArgumentException("The identity provider did not return a usable email address.");
        if (Boolean.FALSE.equals(claims.get("email_verified")))
            throw new IllegalArgumentException("The email address has not been verified at the identity provider.");
        email = email.toLowerCase();

        boolean admin = roles(claims).contains(props.getAdminRole());
        Users user = userService.findByUsername(email);
        if (user == null) {
            user = new Users();
            user.setPassword("Sso" + UUID.randomUUID() + "!9a");      // never used: sign-in is delegated to Keycloak
            UserProfile pf = new UserProfile();
            String given = str(claims.get("given_name")), family = str(claims.get("family_name"));
            pf.setFirstName(given.isBlank() ? email.substring(0, email.indexOf('@')) : given);
            pf.setLastName(family.isBlank() ? "SSO" : family);
            pf.setTitle("Mr.");
            pf.setGender("M");
            pf.setSsn(freeSsn());
            pf.setDob(new Date(631152000000L));                         // 1990-01-01
            pf.setEmailAddress(email);
            pf.setHomePhone("555-555-0100");
            pf.setAddress("1 Demo Street");
            pf.setLocality("Demo City");
            pf.setRegion("DC");
            pf.setPostalCode("00000");
            pf.setCountry("US");
            user.setUserProfile(pf);
            userService.createUser(user, Role.ROLE_USER);
            user = userService.findByUsername(email);
            LOG.info("SSO: created local user {}", email);
        }
        if (admin && !userService.hasRole(user, Role.ROLE_ADMIN)) {
            userService.addRole(user, Role.ROLE_ADMIN);
            user = userService.findByUsername(email);
            LOG.info("SSO: granted admin to {} (Keycloak role {})", email, props.getAdminRole());
        }
        return user;
    }

    private String freeSsn() {
        for (int i = 0; i < 50; i++) {
            String s = String.format("9%02d-%02d-%04d", RND.nextInt(100), RND.nextInt(100), RND.nextInt(10000));
            if (!userService.checkSsnExists(s)) return s;
        }
        throw new IllegalStateException("Could not allocate an identifier for the new SSO user.");
    }

    @SuppressWarnings("unchecked")
    private static List<String> roles(Map<String, Object> c) {
        Object r = c.get("roles");
        if (r instanceof Collection) return ((Collection<Object>) r).stream().map(String::valueOf).toList();
        Object ra = c.get("realm_access");
        if (ra instanceof Map && ((Map<String, Object>) ra).get("roles") instanceof Collection)
            return ((Collection<Object>) ((Map<String, Object>) ra).get("roles")).stream().map(String::valueOf).toList();
        return List.of();
    }

    private static String str(Object o) { return o == null ? "" : o.toString().trim(); }
}
