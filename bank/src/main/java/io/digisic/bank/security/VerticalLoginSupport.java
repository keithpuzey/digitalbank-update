package io.digisic.bank.security;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.security.core.Authentication;

import io.digisic.bank.platform.VerticalRegistry;
import io.digisic.bank.util.Constants;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Keeps every demo vertical in its own "silo" when signing in and out: a visitor who is not signed in is sent to that
 * demo's own branded sign-in page (/v/{key}/login) instead of the Digital Bank one, a failed sign-in returns there, and
 * signing out lands on the demo's public home page (/demo/{key}). Only keys that exist in the registry are honoured.
 */
public class VerticalLoginSupport {

    private static final Pattern VERTICAL_PATH = Pattern.compile("^/v/([a-z0-9_-]+)(/.*)?$");

    private final VerticalRegistry registry;

    public VerticalLoginSupport(VerticalRegistry registry) {
        this.registry = registry;
    }

    /** The vertical key named by the request's "vertical" parameter, or null. */
    public String fromParameter(HttpServletRequest request) {
        return valid(request.getParameter("vertical"));
    }

    /** The vertical key for a /v/{key}/... request path, or null. */
    public String fromPath(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        Matcher m = VERTICAL_PATH.matcher(path);
        return m.matches() ? valid(m.group(1)) : null;
    }

    /** The scenario role named by the "role" parameter, if the vertical in the "vertical" parameter defines it, else null. */
    public String roleFromParameter(HttpServletRequest request) {
        String key = fromParameter(request);
        String role = request.getParameter("role");
        return key != null && role != null && registry.get(key).role(role) != null ? role : null;
    }

    private String valid(String key) {
        return key != null && registry.get(key) != null && !registry.get(key).builtIn ? key : null;
    }

    public LoginUrlAuthenticationEntryPoint entryPoint() {
        return new LoginUrlAuthenticationEntryPoint(Constants.URI_LOGIN) {
            @Override
            protected String determineUrlToUseForThisRequest(HttpServletRequest request, HttpServletResponse response,
                                                             AuthenticationException exception) {
                String key = fromPath(request);
                return key != null ? "/v/" + key + "/login" : super.determineUrlToUseForThisRequest(request, response, exception);
            }
        };
    }

    public SimpleUrlAuthenticationFailureHandler failureHandler() {
        return new SimpleUrlAuthenticationFailureHandler() {
            @Override
            public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                                AuthenticationException exception) throws IOException, ServletException {
                String key = fromParameter(request);
                String role = roleFromParameter(request);
                setDefaultFailureUrl(key != null ? "/v/" + key + "/login?error" + (role != null ? "&role=" + role : "") : Constants.URI_LOGIN_ERR);
                super.onAuthenticationFailure(request, response, exception);
            }
        };
    }

    public LogoutSuccessHandler logoutHandler() {
        return (HttpServletRequest request, HttpServletResponse response, Authentication auth) -> {
            String key = fromParameter(request);
            String asked = request.getParameter("vertical");
            if (key == null && asked != null && registry.get(asked) != null) key = asked;     // Digital Bank returns to its own site too
            if (key == null && registry.get("financial") != null) key = "financial";           // any other sign-out lands on the Digital Bank site
            response.sendRedirect(request.getContextPath() + (key != null ? "/demo/" + key + "?logout" : Constants.URI_LOGOUT_SUCC));
        };
    }
}
