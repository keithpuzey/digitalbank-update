package io.digisic.bank.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class RoleBasedLoginSuccessHandlerTest {

	private final RoleBasedLoginSuccessHandler handler = new RoleBasedLoginSuccessHandler(null);

	private String redirectFor(String... roles) throws Exception {
		MockHttpServletRequest req = new MockHttpServletRequest();
		MockHttpServletResponse res = new MockHttpServletResponse();
		List<SimpleGrantedAuthority> authorities = Arrays.stream(roles).map(SimpleGrantedAuthority::new).toList();
		handler.onAuthenticationSuccess(req, res, new UsernamePasswordAuthenticationToken("u", null, authorities));
		return res.getRedirectedUrl();
	}

	@Test
	void adminsLandOnAdminDashboard() throws Exception {
		assertEquals("/admin", redirectFor("ROLE_USER", "ROLE_ADMIN"));
	}

	@Test
	void accountsWithoutWebRoleAreRefused() throws Exception {
		assertEquals("/login?error", redirectFor("ROLE_API", "ROLE_ADMIN"));
	}

	@Test
	void customersLandOnHome() throws Exception {
		assertEquals("/home", redirectFor("ROLE_USER"));
	}
}
