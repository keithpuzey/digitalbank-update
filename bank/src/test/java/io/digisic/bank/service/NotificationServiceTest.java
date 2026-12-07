package io.digisic.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

import org.junit.jupiter.api.Test;

class NotificationServiceTest {

	@Test
	void onlyInAppPathsAreSafeRedirectTargets() {
		assertTrue(NotificationService.isSafeLink("/billpay"));
		assertTrue(NotificationService.isSafeLink("/disputes?transactionId=5"));
		assertFalse(NotificationService.isSafeLink(null));
		assertFalse(NotificationService.isSafeLink("billpay"));
		assertFalse(NotificationService.isSafeLink("//evil.example.com"));
		assertFalse(NotificationService.isSafeLink("/\\evil.example.com"));
		assertFalse(NotificationService.isSafeLink("https://evil.example.com"));
		assertFalse(NotificationService.isSafeLink("/redirect?to=https://evil.example.com"));
		assertFalse(NotificationService.isSafeLink("javascript:alert(1)"));
	}

	@Test
	void relativeTimes() {
		NotificationService service = new NotificationService();
		Instant now = Instant.now();
		assertEquals("Just now", service.ago(Date.from(now.minusSeconds(20))));
		assertEquals("5 min ago", service.ago(Date.from(now.minus(Duration.ofMinutes(5)))));
		assertEquals("3 hr ago", service.ago(Date.from(now.minus(Duration.ofHours(3)).minusSeconds(30))));
		Date fourDaysAgo = Date.from(LocalDate.now().minusDays(4).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant());
		assertEquals("4 days ago", service.ago(fourDaysAgo));
		assertEquals("", service.ago(null));
	}
}
