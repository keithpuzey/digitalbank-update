package io.digisic.bank.idp;

import java.util.*;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Endpoints of the built-in OAuth 2.0 / OpenID Connect server: discovery, authorize, token, userinfo, keys. */
@Controller
@RequestMapping("/idp")
public class IdpController {
    @Autowired private IdpService idp;
    @Autowired private AuthenticationManager authManager;
    @Autowired private AuditService audit;

    public static String issuer(HttpServletRequest req) {
        int port = req.getServerPort();
        boolean std = port <= 0 || ("https".equals(req.getScheme()) && port == 443) || ("http".equals(req.getScheme()) && port == 80);
        return req.getScheme() + "://" + req.getServerName() + (std ? "" : ":" + port) + req.getContextPath() + "/idp";
    }

    @GetMapping(value = "/.well-known/openid-configuration", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public Map<String, Object> discovery(HttpServletRequest req) {
        String i = issuer(req);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("issuer", i);
        m.put("authorization_endpoint", i + "/authorize");
        m.put("token_endpoint", i + "/token");
        m.put("userinfo_endpoint", i + "/userinfo");
        m.put("jwks_uri", i + "/jwks");
        m.put("response_types_supported", List.of("code"));
        m.put("grant_types_supported", List.of("authorization_code", "refresh_token"));
        m.put("subject_types_supported", List.of("public"));
        m.put("id_token_signing_alg_values_supported", List.of("RS256"));
        m.put("scopes_supported", List.of("openid", "profile", "email"));
        m.put("token_endpoint_auth_methods_supported", List.of("none"));
        m.put("code_challenge_methods_supported", List.of("S256", "plain"));
        m.put("claims_supported", List.of("sub", "preferred_username", "name", "email", "roles", "nonce"));
        return m;
    }

    @GetMapping(value = "/jwks", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public Map<String, Object> jwks() { return idp.jwks(); }

    // ---------------------------------------------------------------- authorize

    @GetMapping("/authorize")
    public String authorize(@RequestParam Map<String, String> p, HttpServletRequest req, HttpServletResponse res, Model model) throws Exception {
        if (!idp.redirectAllowed(p.get("redirect_uri"))) return error(model, res, "invalid_request", "redirect_uri is missing or not registered");
        try {
            String txn = idp.begin(p);
            model.addAttribute("step", "login");
            model.addAttribute("txn", txn);
            model.addAttribute("scopes", p.getOrDefault("scope", "openid profile email").split("\\s+"));
            return "idp/page";
        } catch (IdpService.OAuthError e) {
            return back(p, e, res);
        }
    }

    @PostMapping("/authorize/login")
    public String login(@RequestParam String txn, @RequestParam String username, @RequestParam String password, Model model, HttpServletResponse res, jakarta.servlet.http.HttpServletRequest req) {
        IdpService.Pending x = idp.pending.get(txn);
        if (x == null) return error(model, res, "invalid_request", "The sign-in request expired. Start again.");
        try {
            req.setAttribute(AuditService.SKIP_LOGIN_EVENT, Boolean.TRUE); req.setAttribute(AuditService.SKIP_FAILURE_EVENT, Boolean.TRUE);   // an OAuth 2 sign-in is counted once, when the client signs the person in to the bank
            Authentication a = authManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(username.trim(), password));
            x.username = a.getName();
            model.addAttribute("step", "consent");
            model.addAttribute("txn", txn);
            model.addAttribute("user", a.getName());
            model.addAttribute("scopes", x.scope.split("\\s+"));
            return "idp/page";
        } catch (AuthenticationException e) {
            audit.record(username.trim(), AuditService.LOGIN_FAILURE, null, "OAuth 2 server: invalid credentials", false);
            model.addAttribute("step", "login");
            model.addAttribute("txn", txn);
            model.addAttribute("scopes", x.scope.split("\\s+"));
            model.addAttribute("bad", true);
            return "idp/page";
        }
    }

    @PostMapping("/authorize/consent")
    public String consent(@RequestParam String txn, @RequestParam(defaultValue = "deny") String decision, Model model, HttpServletResponse res) throws Exception {
        IdpService.Pending x = idp.pending.get(txn);
        if (x == null || x.username == null) return error(model, res, "invalid_request", "The sign-in request expired. Start again.");
        if (!"allow".equals(decision)) {
            idp.pending.remove(txn);
            return "redirect:" + append(x.redirectUri, "error", "access_denied", "state", x.state, "iss", null);
        }
        var u = (io.digisic.bank.model.security.Users) loadUser(x.username);
        String name = x.username;
        List<String> roles = u.getAuthorities().stream().map(g -> g.getAuthority()).toList();
        String code = idp.issueCode(txn, x.username, x.username.contains("@") ? x.username : x.username + "@digitalbank.demo", name, roles);
        audit.record(x.username, "OAUTH2_CODE_ISSUED", null, "OAuth 2 server: authorization code issued", true);
        return "redirect:" + append(x.redirectUri, "code", code, "state", x.state, "iss", null);
    }

    @Autowired private io.digisic.bank.service.UserSecurityService users;
    private Object loadUser(String name) { return users.loadUserByUsername(name); }

    // ---------------------------------------------------------------- token / userinfo

    @PostMapping(value = "/token", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> token(@RequestParam Map<String, String> p, HttpServletRequest req) {
        HttpHeaders h = new HttpHeaders();
        h.setCacheControl("no-store"); h.add("Pragma", "no-cache");
        try {
            return new ResponseEntity<>(idp.token(p, issuer(req)), h, HttpStatus.OK);
        } catch (IdpService.OAuthError e) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("error", e.error); m.put("error_description", e.getMessage());
            return new ResponseEntity<>(m, h, HttpStatus.BAD_REQUEST);
        }
    }

    @GetMapping(value = "/userinfo", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> userinfo(@RequestHeader(value = "Authorization", required = false) String auth, HttpServletRequest req) {
        try {
            if (auth == null || !auth.startsWith("Bearer ")) throw new IllegalArgumentException();
            var c = idp.verify(auth.substring(7), issuer(req));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("sub", c.getSubject()); m.put("preferred_username", c.getSubject()); m.put("name", c.getSubject());
            m.put("email", c.getSubject().contains("@") ? c.getSubject() : c.getSubject() + "@digitalbank.demo"); m.put("roles", c.get("roles"));
            return ResponseEntity.ok(m);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).header("WWW-Authenticate", "Bearer error=\"invalid_token\"").body(Map.of("error", "invalid_token"));
        }
    }

    /** A simple redirect target that shows the code and state, for trying the flow with curl or Postman. */
    @GetMapping("/debug")
    public String debug(@RequestParam Map<String, String> p, Model model) {
        model.addAttribute("step", "debug");
        model.addAttribute("params", p);
        return "idp/page";
    }

    // ---------------------------------------------------------------- helpers

    private String error(Model model, HttpServletResponse res, String code, String desc) {
        res.setStatus(400);
        model.addAttribute("step", "error"); model.addAttribute("err", code); model.addAttribute("desc", desc);
        return "idp/page";
    }

    private String back(Map<String, String> p, IdpService.OAuthError e, HttpServletResponse res) {
        return "redirect:" + append(p.get("redirect_uri"), "error", e.error, "error_description", e.getMessage(), "state", p.get("state"));
    }

    static String append(String base, String... kv) {
        StringBuilder sb = new StringBuilder(base).append(base.contains("?") ? "&" : "?");
        boolean first = true;
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (kv[i + 1] == null) continue;
            if (!first) sb.append('&');
            sb.append(kv[i]).append('=').append(java.net.URLEncoder.encode(kv[i + 1], java.nio.charset.StandardCharsets.UTF_8));
            first = false;
        }
        return sb.toString();
    }
}
