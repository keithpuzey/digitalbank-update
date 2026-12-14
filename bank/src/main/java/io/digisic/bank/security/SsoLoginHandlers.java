package io.digisic.bank.security;

import java.io.IOException;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.AuditService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Success, failure and logout behaviour for the Keycloak sign-in. */
public final class SsoLoginHandlers {
    static final String ID_TOKEN = "sso.idToken";
    private SsoLoginHandlers() {}

    /** After Keycloak authenticates the person, switch to the local Digital Bank user and carry on as a normal sign-in. */
    public static AuthenticationSuccessHandler success(SsoUserService users, AuditService audit, RoleBasedLoginSuccessHandler next) {
        return (HttpServletRequest req, HttpServletResponse res, Authentication auth) -> {
            if (!(auth.getPrincipal() instanceof OidcUser oidc)) { res.sendRedirect(req.getContextPath() + "/login?ssoError"); return; }
            Users user;
            try {
                java.util.Map<String, Object> claims = new java.util.HashMap<>(oidc.getClaims());
                user = users.resolve(claims);
            } catch (RuntimeException e) {
                audit.record(oidc.getPreferredUsername() == null ? oidc.getSubject() : oidc.getPreferredUsername(),
                        AuditService.LOGIN_FAILURE, null, "SSO (Keycloak): " + e.getMessage(), false);
                SecurityContextHolder.clearContext();
                req.getSession().invalidate();
                res.sendRedirect(req.getContextPath() + "/login?ssoError");
                return;
            }
            if (!user.isEnabled() || !user.isAccountNonLocked()) {
                audit.record(user.getUsername(), AuditService.LOGIN_FAILURE, null, "SSO (Keycloak): account is disabled or locked", false);
                SecurityContextHolder.clearContext();
                req.getSession().invalidate();
                res.sendRedirect(req.getContextPath() + "/login?ssoError");
                return;
            }
            Authentication local = UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
            SecurityContext ctx = SecurityContextHolder.createEmptyContext();
            ctx.setAuthentication(local);
            SecurityContextHolder.setContext(ctx);
            req.getSession().setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, ctx);
            req.getSession().setAttribute(ID_TOKEN, oidc.getIdToken().getTokenValue());
            audit.record(user.getUsername(), AuditService.LOGIN_SUCCESS, null, "SSO (Keycloak)", true);
            next.onAuthenticationSuccess(req, res, local);
        };
    }

    public static AuthenticationFailureHandler failure(AuditService audit) {
        return (HttpServletRequest req, HttpServletResponse res, org.springframework.security.core.AuthenticationException ex) -> {
            audit.record("sso", AuditService.LOGIN_FAILURE, null, "SSO (Keycloak): " + ex.getClass().getSimpleName(), false);
            res.sendRedirect(req.getContextPath() + "/login?ssoError");
        };
    }

    /** Signing out of the bank also ends the Keycloak session, so "Sign in with SSO" asks for credentials again. */
    public static LogoutSuccessHandler logout(SsoProperties props, LogoutSuccessHandler normal) {
        return (HttpServletRequest req, HttpServletResponse res, Authentication auth) -> {
            Object hint = req.getAttribute(ID_TOKEN);
            if (hint == null) { normal.onLogoutSuccess(req, res, auth); return; }
            int port = req.getServerPort();
            boolean std = port <= 0 || ("https".equals(req.getScheme()) && port == 443) || ("http".equals(req.getScheme()) && port == 80);
            String key = req.getParameter("vertical");
            if (key == null || !key.matches("[a-z0-9_-]+")) key = "financial";
            String back = req.getScheme() + "://" + req.getServerName() + (std ? "" : ":" + port) + req.getContextPath() + "/demo/" + key + "?logout";
            res.sendRedirect(props.endSessionUri() + "?id_token_hint=" + java.net.URLEncoder.encode(String.valueOf(hint), "UTF-8")
                    + "&post_logout_redirect_uri=" + java.net.URLEncoder.encode(back, "UTF-8"));
        };
    }

    /** Runs before the session is destroyed: remembers the ID token for the logout redirect. */
    public static org.springframework.security.web.authentication.logout.LogoutHandler captureIdToken() {
        return (req, res, auth) -> {
            jakarta.servlet.http.HttpSession s = req.getSession(false);
            if (s != null && s.getAttribute(ID_TOKEN) != null) req.setAttribute(ID_TOKEN, s.getAttribute(ID_TOKEN));
        };
    }
}
