package io.digisic.bank.controller.mobile;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import io.digisic.bank.idp.IdpController;
import io.digisic.bank.idp.IdpService;
import io.digisic.bank.idp.MobileHandoff;
import io.digisic.bank.model.security.Role;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.security.SsoProperties;
import io.digisic.bank.security.SsoUserService;
import io.digisic.bank.service.AuditService;
import io.digisic.bank.service.UserService;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Sign-in methods for the Android and iOS apps. Each one ends in the normal bank bearer token, so the rest of the app is unchanged:
 * GET options, POST oauth2 (ID token from the built-in server), POST sso (Keycloak access token), POST handoff (code from a web sign-in).
 */
@RestController
@RequestMapping("/api/v1/auth")
public class MobileAuthController {
    public static final String REDIRECT = "digitalbank://oauth/callback";
    public static final String MOBILE_CLIENT = "digitalbank-mobile";

    @Autowired private UserService userService;
    @Autowired private IdpService idp;
    @Autowired private MobileHandoff handoff;
    @Autowired private SsoProperties sso;
    @Autowired private SsoUserService ssoUsers;
    @Autowired private AuditService audit;

    /** What the app may offer on its sign-in screen, and the endpoints it needs. */
    @GetMapping("/options")
    public Map<String, Object> options(HttpServletRequest req) {
        String base = req.getRequestURL().toString().replaceAll("/api/v1/auth/options$", "");
        String issuer = IdpController.issuer(req);
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("redirectUri", REDIRECT);
        o.put("desktopRedirectUri", IdpService.DESKTOP_REDIRECT);   // loopback address the Windows app listens on
        Map<String, Object> oauth = new LinkedHashMap<>();
        oauth.put("enabled", true);
        oauth.put("label", "Sign in with OAuth 2");
        oauth.put("clientId", IdpService.CLIENT_ID);
        oauth.put("authorizationEndpoint", issuer + "/authorize");
        oauth.put("tokenEndpoint", issuer + "/token");
        oauth.put("exchangeEndpoint", base + "/api/v1/auth/oauth2");
        oauth.put("scope", "openid profile email");
        o.put("oauth2", oauth);
        Map<String, Object> kc = new LinkedHashMap<>();
        kc.put("enabled", sso.isEnabled());
        kc.put("label", sso.getLabel());
        kc.put("clientId", MOBILE_CLIENT);
        kc.put("authorizationEndpoint", sso.authorizationUri());
        kc.put("tokenEndpoint", sso.getRealmUrl() + "/protocol/openid-connect/token");
        kc.put("exchangeEndpoint", base + "/api/v1/auth/sso");
        kc.put("scope", "openid profile email");
        o.put("sso", kc);
        Map<String, Object> web = new LinkedHashMap<>();
        web.put("enabled", true);
        web.put("label", "More sign-in options");
        web.put("url", base + "/login-options?app=mobile");
        web.put("desktopUrl", base + "/login-options?app=desktop");
        web.put("exchangeEndpoint", base + "/api/v1/auth/handoff");
        o.put("web", web);
        return o;
    }

    /** ID token from the built-in OAuth 2 server (the app did the PKCE exchange itself). */
    @PostMapping("/oauth2")
    public ResponseEntity<?> oauth2(@RequestParam("id_token") String idToken, @RequestParam(value = "nonce", required = false) String nonce,
                                    HttpServletRequest req) {
        try {
            var claims = idp.verify(idToken, IdpController.issuer(req));
            if (!IdpService.CLIENT_ID.equals(String.valueOf(claims.getAudience().iterator().next()))) throw new IllegalArgumentException("audience");
            if (nonce != null && !nonce.equals(claims.get("nonce"))) throw new IllegalArgumentException("nonce");
            audit.record(claims.getSubject(), AuditService.LOGIN_SUCCESS, null, "App sign-in: OAuth 2 (built-in server)", true);
            return ResponseEntity.ok(token(userService.findByUsername(claims.getSubject())));
        } catch (RuntimeException e) {
            return unauthorized("The OAuth 2 sign-in could not be verified.");
        }
    }

    /** Access token from Keycloak (the app did the PKCE exchange with the public mobile client). Checked by asking Keycloak. */
    @PostMapping("/sso")
    public ResponseEntity<?> sso(@RequestParam("access_token") String accessToken) {
        if (!sso.isEnabled()) return unauthorized("Single sign-on is not enabled on this server.");
        try {
            org.springframework.http.HttpHeaders h = new org.springframework.http.HttpHeaders();
            h.setBearerAuth(accessToken);
            @SuppressWarnings("unchecked")
            Map<String, Object> claims = new RestTemplate().exchange(sso.userInfoUri(), org.springframework.http.HttpMethod.GET,
                    new org.springframework.http.HttpEntity<>(h), Map.class).getBody();
            if (claims == null) throw new IllegalArgumentException("no claims");
            Users user = ssoUsers.resolve(new java.util.HashMap<>(claims));
            if (!userService.hasRole(user, Role.ROLE_API)) { userService.addRole(user, Role.ROLE_API); user = userService.findByUsername(user.getUsername()); }
            audit.record(user.getUsername(), AuditService.LOGIN_SUCCESS, null, "App sign-in: SSO (Keycloak)", true);
            return ResponseEntity.ok(token(user));
        } catch (RestClientException | IllegalArgumentException e) {
            audit.record("sso", AuditService.LOGIN_FAILURE, null, "App sign-in: SSO failed", false);
            return unauthorized("The single sign-on token was not accepted.");
        }
    }

    /** One-time code from a web sign-in shown in the app's web view. */
    @PostMapping("/handoff")
    public ResponseEntity<?> handoff(@RequestParam("code") String code) {
        String username = handoff.redeem(code);
        if (username == null) return unauthorized("The sign-in code is invalid or has expired.");
        audit.record(username, AuditService.LOGIN_SUCCESS, null, "App sign-in: web sign-in", true);
        return ResponseEntity.ok(token(userService.findByUsername(username)));
    }

    private Map<String, Object> token(Users user) {
        Users u = user;
        if (!userService.hasRole(u, Role.ROLE_API)) { userService.addRole(u, Role.ROLE_API); u = userService.findByUsername(u.getUsername()); }
        String jwt = userService.issueToken(u);
        long seconds = userService.getTokenValiditySeconds();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("authToken", jwt);
        m.put("tokenType", "Bearer");
        m.put("expiresIn", seconds);
        m.put("expiresAt", Instant.now().plusSeconds(seconds).toString());
        return m;
    }

    private static ResponseEntity<Map<String, Object>> unauthorized(String msg) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", 401); m.put("error", "Unauthorized"); m.put("message", msg);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(m);
    }
}
