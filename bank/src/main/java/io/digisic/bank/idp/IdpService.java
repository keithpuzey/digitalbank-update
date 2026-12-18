package io.digisic.bank.idp;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;

/**
 * Built-in OAuth 2.0 / OpenID Connect authorization server for demos. Authorization Code grant with PKCE (S256 or plain),
 * state and nonce, refresh tokens, RS256 signed JWT access and ID tokens. State lives in memory and is lost on restart.
 */
@Service
public class IdpService {
    public static final String CLIENT_ID = "digitalbank-oauth";
    private static final SecureRandom RND = new SecureRandom();

    private final KeyPair keys;
    private final String kid;
    private final Set<String> extraRedirects = new HashSet<>();

    final Map<String, Pending> pending = new ConcurrentHashMap<>();   // txn -> authorize request waiting for sign-in/consent
    final Map<String, Grant> codes = new ConcurrentHashMap<>();       // authorization code -> grant
    final Map<String, Grant> refresh = new ConcurrentHashMap<>();     // refresh token -> grant

    public static class Pending {
        public String clientId, redirectUri, scope, state, nonce, challenge, method, username; public long created = System.currentTimeMillis();
    }
    public static class Grant {
        public String clientId, redirectUri, scope, nonce, challenge, method, username, email, name; public List<String> roles = List.of();
        public long created = System.currentTimeMillis(); public long authTime = System.currentTimeMillis();
    }
    public static class OAuthError extends RuntimeException {
        public final String error;
        public OAuthError(String error, String description) { super(description); this.error = error; }
    }

    public IdpService(@Value("${io.digisic.idp.redirect-uris:}") String extra) throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        keys = g.generateKeyPair();
        kid = b64(sha256(keys.getPublic().getEncoded())).substring(0, 16);
        for (String s : extra.split(",")) if (!s.isBlank()) extraRedirects.add(s.trim());
    }

    public static String random(int bytes) { byte[] b = new byte[bytes]; RND.nextBytes(b); return b64(b); }
    public static String b64(byte[] b) { return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }
    static byte[] sha256(byte[] in) { try { return MessageDigest.getInstance("SHA-256").digest(in); } catch (Exception e) { throw new IllegalStateException(e); } }
    public static String challengeOf(String verifier) { return b64(sha256(verifier.getBytes(StandardCharsets.US_ASCII))); }

    private void sweep() {
        long old = System.currentTimeMillis() - 10 * 60_000L;
        pending.values().removeIf(p -> p.created < old);
        codes.values().removeIf(c -> c.created < old);
    }

    /** Where the Windows desktop app listens for the browser to come back (loopback address, fixed port). */
    public static final String DESKTOP_REDIRECT = "http://127.0.0.1:53682/callback";

    public boolean redirectAllowed(String uri) {
        if (uri == null || uri.isBlank()) return false;
        if (extraRedirects.contains(uri) || "digitalbank://oauth/callback".equals(uri) || DESKTOP_REDIRECT.equals(uri)) return true;
        String path;
        try { path = new java.net.URI(uri).getPath(); } catch (Exception e) { return false; }
        if (path == null) return false;
        return path.endsWith("/login-options/oauth2/callback") || path.endsWith("/login-options/oauth2/spa") || path.endsWith("/idp/debug");
    }

    /** Validates an authorize request and parks it until the person signs in. Returns the transaction id. */
    public String begin(Map<String, String> p) {
        sweep();
        if (!"code".equals(p.get("response_type"))) throw new OAuthError("unsupported_response_type", "response_type must be code");
        if (!CLIENT_ID.equals(p.get("client_id"))) throw new OAuthError("unauthorized_client", "Unknown client_id. Use " + CLIENT_ID);
        Pending x = new Pending();
        x.clientId = p.get("client_id");
        x.redirectUri = p.get("redirect_uri");
        x.scope = p.getOrDefault("scope", "openid profile email");
        x.state = p.get("state");
        x.nonce = p.get("nonce");
        x.challenge = p.get("code_challenge");
        x.method = p.getOrDefault("code_challenge_method", x.challenge == null ? null : "plain");
        if (x.challenge == null || x.challenge.isBlank()) throw new OAuthError("invalid_request", "code_challenge is required (PKCE)");
        if (!"S256".equals(x.method) && !"plain".equals(x.method)) throw new OAuthError("invalid_request", "code_challenge_method must be S256 or plain");
        String txn = random(18);
        pending.put(txn, x);
        return txn;
    }

    /** After sign-in and consent: issues a single-use authorization code. */
    public String issueCode(String txn, String username, String email, String name, List<String> roles) {
        Pending x = pending.remove(txn);
        if (x == null) throw new OAuthError("invalid_request", "The sign-in request expired. Start again.");
        Grant g = new Grant();
        g.clientId = x.clientId; g.redirectUri = x.redirectUri; g.scope = x.scope; g.nonce = x.nonce;
        g.challenge = x.challenge; g.method = x.method; g.username = username; g.email = email; g.name = name; g.roles = roles;
        String code = random(24);
        codes.put(code, g);
        return code;
    }

    public Map<String, Object> token(Map<String, String> p, String issuer) {
        String type = p.get("grant_type");
        Grant g;
        if ("authorization_code".equals(type)) {
            g = codes.remove(p.get("code"));    // single use
            if (g == null) throw new OAuthError("invalid_grant", "The code is invalid, expired or already used");
            if (System.currentTimeMillis() - g.created > 120_000) throw new OAuthError("invalid_grant", "The code has expired");
            if (!Objects.equals(g.clientId, p.get("client_id"))) throw new OAuthError("invalid_client", "client_id does not match the code");
            if (!Objects.equals(g.redirectUri, p.get("redirect_uri"))) throw new OAuthError("invalid_grant", "redirect_uri does not match the authorize request");
            String v = p.get("code_verifier");
            if (v == null || v.length() < 43 || v.length() > 128) throw new OAuthError("invalid_grant", "code_verifier is required (43 to 128 characters)");
            String expect = "S256".equals(g.method) ? challengeOf(v) : v;
            if (!MessageDigest.isEqual(expect.getBytes(StandardCharsets.UTF_8), g.challenge.getBytes(StandardCharsets.UTF_8)))
                throw new OAuthError("invalid_grant", "PKCE verification failed: code_verifier does not match code_challenge");
        } else if ("refresh_token".equals(type)) {
            g = refresh.remove(p.get("refresh_token"));   // rotation
            if (g == null) throw new OAuthError("invalid_grant", "The refresh token is invalid or already used");
        } else {
            throw new OAuthError("unsupported_grant_type", "grant_type must be authorization_code or refresh_token");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        String access = jwt(issuer, g, "access", null);
        out.put("access_token", access);
        out.put("token_type", "Bearer");
        out.put("expires_in", 3600);
        if (g.scope != null && Arrays.asList(g.scope.split("\\s+")).contains("openid")) out.put("id_token", jwt(issuer, g, "id", access));
        String rt = random(32);
        Grant next = new Grant();
        next.clientId = g.clientId; next.redirectUri = g.redirectUri; next.scope = g.scope; next.username = g.username;
        next.email = g.email; next.name = g.name; next.roles = g.roles; next.authTime = g.authTime;
        refresh.put(rt, next);
        out.put("refresh_token", rt);
        out.put("scope", g.scope);
        return out;
    }

    private String jwt(String issuer, Grant g, String kind, String accessForHash) {
        Date now = new Date();
        var b = Jwts.builder().header().keyId(kid).type("id".equals(kind) ? "JWT" : "at+jwt").and()
                .issuer(issuer).subject(g.username).audience().add(g.clientId).and()
                .issuedAt(now).expiration(new Date(now.getTime() + 3600_000L)).id(random(12))
                .claim("scope", g.scope).claim("auth_time", g.authTime / 1000);
        if ("id".equals(kind)) {
            b.claim("preferred_username", g.username).claim("name", g.name).claim("email", g.email).claim("roles", g.roles);
            if (g.nonce != null) b.claim("nonce", g.nonce);
            byte[] h = sha256(accessForHash.getBytes(StandardCharsets.US_ASCII));
            b.claim("at_hash", b64(Arrays.copyOf(h, 16)));
        } else {
            b.claim("client_id", g.clientId).claim("roles", g.roles);
        }
        return b.signWith(keys.getPrivate(), Jwts.SIG.RS256).compact();
    }

    /** Verifies a token issued by this server. */
    public Claims verify(String token, String issuer) {
        return Jwts.parser().verifyWith(keys.getPublic()).requireIssuer(issuer).build().parseSignedClaims(token).getPayload();
    }

    public Map<String, Object> jwks() {
        RSAPublicKey k = (RSAPublicKey) keys.getPublic();
        Map<String, Object> jwk = new LinkedHashMap<>();
        jwk.put("kty", "RSA"); jwk.put("use", "sig"); jwk.put("alg", "RS256"); jwk.put("kid", kid);
        jwk.put("n", b64(unsigned(k.getModulus()))); jwk.put("e", b64(unsigned(k.getPublicExponent())));
        return Map.of("keys", List.of(jwk));
    }
    private static byte[] unsigned(BigInteger v) {
        byte[] b = v.toByteArray();
        return b.length > 1 && b[0] == 0 ? Arrays.copyOfRange(b, 1, b.length) : b;
    }
}
