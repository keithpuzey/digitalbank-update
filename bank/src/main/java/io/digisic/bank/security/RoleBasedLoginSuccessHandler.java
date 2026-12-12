package io.digisic.bank.security;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;

import io.digisic.bank.model.security.Role;
import io.digisic.bank.service.AuditService;
import io.digisic.bank.util.Constants;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/*
 * Web form login landing:
 *  - accounts without ROLE_USER (e.g. the API-only admin@demo.io) are refused web access;
 *  - administrators always land on the admin dashboard;
 *  - everyone else returns to the page they requested, or the home page.
 */
public class RoleBasedLoginSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

	public static final String URI_ADMIN_DASHBOARD = "/admin";

	private final AuditService auditService;

	public RoleBasedLoginSuccessHandler(AuditService auditService) {
		this.auditService = auditService;
		setDefaultTargetUrl(Constants.URI_HOME);
	}

	@Override
	public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
			Authentication authentication) throws ServletException, IOException {
		if (!hasRole(authentication, Role.ROLE_USER)) {
			if (auditService != null) {
				auditService.record(authentication.getName(), AuditService.LOGIN_FAILURE, null,
						"Web sign-in not permitted for this account", false);
			}
			SecurityContextHolder.clearContext();
			HttpSession session = request.getSession(false);
			if (session != null) session.invalidate();
			getRedirectStrategy().sendRedirect(request, response, Constants.URI_LOGIN_ERR);
			return;
		}
		if (hasRole(authentication, Role.ROLE_ADMIN)) {
			// A direct link to a demo (/v/...) is honoured for administrators too; anything else lands on the dashboard.
			org.springframework.security.web.savedrequest.SavedRequest saved =
					new org.springframework.security.web.savedrequest.HttpSessionRequestCache().getRequest(request, response);
			if (saved != null && saved.getRedirectUrl() != null && (saved.getRedirectUrl().contains("/v/") || saved.getRedirectUrl().contains("/admin/platform"))) {
				super.onAuthenticationSuccess(request, response, authentication);
				return;
			}
			clearAuthenticationAttributes(request);
			getRedirectStrategy().sendRedirect(request, response, URI_ADMIN_DASHBOARD);
			return;
		}
		super.onAuthenticationSuccess(request, response, authentication);
	}

	private static boolean hasRole(Authentication authentication, String role) {
		return authentication.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
	}
}
