package io.digisic.bank.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import io.digisic.bank.model.AuditChannel;
import io.digisic.bank.util.ClientChannel.Result;

class ClientChannelTest {

	private static final String CHROME_MAC = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";
	private static final String SAFARI_IPHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1";

	@Test
	void explicitAppHeadersWinAndIncludeVersion() {
		Result android = ClientChannel.detect("/api/v1/auth", "Android", "1.9.0", "okhttp/4.12.0");
		assertEquals(AuditChannel.ANDROID, android.channel());
		assertEquals("Version 1.9.0", android.client());

		Result ios = ClientChannel.detect("/api/v1/goals", "ios", "2.0 (45)", "DigitalBank/45 CFNetwork/1568 Darwin/24.0.0");
		assertEquals(AuditChannel.IOS, ios.channel());
		assertEquals("Version 2.0 (45)", ios.client());
	}

	@Test
	void apiCallsWithoutHeadersAreClassifiedByUserAgent() {
		assertEquals(AuditChannel.ANDROID, ClientChannel.detect("/api/v1/auth", null, null, "okhttp/4.12.0").channel());
		assertEquals(AuditChannel.IOS, ClientChannel.detect("/api/v1/auth", null, null, "DigitalBank/1 CFNetwork/1568.100.1 Darwin/24.0.0").channel());
		Result curl = ClientChannel.detect("/api/v1/auth", null, null, "curl/8.7.1");
		assertEquals(AuditChannel.API, curl.channel());
		assertEquals("curl/8.7.1", curl.client());
	}

	@Test
	void browserRequestsAreWebEvenOnPhones() {
		Result desktop = ClientChannel.detect("/login", null, null, CHROME_MAC);
		assertEquals(AuditChannel.WEB, desktop.channel());
		assertEquals("Chrome on macOS", desktop.client());
		Result phone = ClientChannel.detect("/home", null, null, SAFARI_IPHONE);
		assertEquals(AuditChannel.WEB, phone.channel());
		assertEquals("Safari on iOS", phone.client());
	}

	@Test
	void noRequestIsSystem() {
		Result r = ClientChannel.detect(null);
		assertEquals(AuditChannel.SYSTEM, r.channel());
		assertNull(r.client());
	}
}
