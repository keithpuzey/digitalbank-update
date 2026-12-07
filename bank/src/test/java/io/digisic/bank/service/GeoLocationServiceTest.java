package io.digisic.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class GeoLocationServiceTest {

	// Lookups disabled so tests never call the external service
	private final GeoLocationService geo = new GeoLocationService(false, "http://invalid/{ip}", 100);

	@Test
	void clientIpPrefersFirstForwardedHop() {
		MockHttpServletRequest req = new MockHttpServletRequest();
		req.setRemoteAddr("10.0.0.5");
		req.addHeader("X-Forwarded-For", "203.0.113.7, 10.0.0.1");
		assertEquals("203.0.113.7", geo.clientIp(req));
	}

	@Test
	void clientIpFallsBackToRemoteAddrAndRejectsNonIpHeaders() {
		MockHttpServletRequest req = new MockHttpServletRequest();
		req.setRemoteAddr("192.168.1.20");
		assertEquals("192.168.1.20", geo.clientIp(req));

		req.addHeader("X-Forwarded-For", "<script>evil.example.com");
		assertNull(geo.clientIp(req));
		assertNull(geo.clientIp(null));
	}

	@Test
	void locateLabelsLocalAndPrivateAddressesWithoutLookup() {
		assertEquals(GeoLocationService.LOCALHOST, geo.locate("127.0.0.1"));
		assertEquals(GeoLocationService.LOCALHOST, geo.locate("::1"));
		assertEquals(GeoLocationService.PRIVATE_NETWORK, geo.locate("10.1.2.3"));
		assertEquals(GeoLocationService.PRIVATE_NETWORK, geo.locate("172.16.0.9"));
		assertEquals(GeoLocationService.PRIVATE_NETWORK, geo.locate("fd00::1"));
		assertNull(geo.locate("8.8.8.8"));
		assertNull(geo.locate("not-an-ip"));
	}
}
