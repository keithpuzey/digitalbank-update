package io.digisic.bank.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.digisic.bank.repository.AuditEventRepository;

class AuditActivityServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 6, 15);

	private static Date at(LocalDate d, int hour) {
		return Date.from(d.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant());
	}

	private AuditActivityService service(List<Object[]> rows) {
		AuditEventRepository repo = mock(AuditEventRepository.class);
		when(repo.findActivity(any(Date.class), any(Date.class))).thenReturn(rows);
		return new AuditActivityService(repo);
	}

	private List<Object[]> sample() {
		return List.of(
				new Object[] { at(TODAY, 9), "LOGIN_SUCCESS", "WEB", "London", true },
				new Object[] { at(TODAY, 9), "LOGIN_FAILURE", "WEB", "London", false },
				new Object[] { at(TODAY, 14), "LOGIN_SUCCESS", "IOS", null, true },
				new Object[] { at(TODAY.minusDays(1), 10), "P2P_TRANSFER", "SYSTEM", "Paris", true });
	}

	@Test
	void todayIsHourlyWithTwentyFourBuckets() {
		var rep = service(sample()).report(AuditActivityService.Span.TODAY, null, null,
				AuditActivityService.Dimension.EVENT, AuditActivityService.Dimension.CHANNEL, false, Set.of(), TODAY);
		assertTrue(rep.hourly());
		assertEquals(24, rep.labels().size());
		assertEquals(3, rep.total());
		assertEquals(1, rep.failed());
	}

	@Test
	void sevenDayRangeHasSevenDailyBuckets() {
		var rep = service(sample()).report(AuditActivityService.Span.D7, null, null,
				AuditActivityService.Dimension.EVENT, AuditActivityService.Dimension.CHANNEL, false, Set.of(), TODAY);
		assertEquals(7, rep.labels().size());
		assertEquals(4, rep.total());
	}

	@Test
	void excludeFiltersOutSelectedChannel() {
		var rep = service(sample()).report(AuditActivityService.Span.D7, null, null,
				AuditActivityService.Dimension.EVENT, AuditActivityService.Dimension.CHANNEL, false, Set.of("SYSTEM"), TODAY);
		assertEquals(3, rep.total());
		assertTrue(rep.series().stream().noneMatch(s -> s.key().equals("P2P_TRANSFER")));
	}

	@Test
	void includeKeepsOnlySelectedEvents() {
		var rep = service(sample()).report(AuditActivityService.Span.D7, null, null,
				AuditActivityService.Dimension.CHANNEL, AuditActivityService.Dimension.EVENT, true, Set.of("LOGIN_SUCCESS"), TODAY);
		assertEquals(2, rep.total());
		assertEquals(0, rep.failed());
	}

	@Test
	void missingLocationIsGroupedAsUnknown() {
		var rep = service(sample()).report(AuditActivityService.Span.D7, null, null,
				AuditActivityService.Dimension.LOCATION, AuditActivityService.Dimension.CHANNEL, false, Set.of(), TODAY);
		assertTrue(rep.series().stream().anyMatch(s -> s.key().equals("UNKNOWN")));
	}

	@Test
	void customRangeIsClampedAndInvalidFallsBackToSevenDays() {
		var svc = service(List.of());
		assertEquals(90, svc.window(AuditActivityService.Span.CUSTOM, TODAY.minusDays(400), TODAY, TODAY).buckets());
		assertEquals(7, svc.window(AuditActivityService.Span.CUSTOM, TODAY, TODAY.minusDays(3), TODAY).buckets());
	}

	@Test
	void seriesBeyondTheTopFiveFoldIntoOther() {
		var rows = new java.util.ArrayList<Object[]>();
		for (int i = 0; i < 8; i++) rows.add(new Object[] { at(TODAY, 9), "EVENT_" + i, "WEB", "X", true });
		var rep = service(rows).report(AuditActivityService.Span.TODAY, null, null,
				AuditActivityService.Dimension.EVENT, AuditActivityService.Dimension.CHANNEL, false, Set.of(), TODAY);
		assertEquals(6, rep.series().size());
		assertEquals("__OTHER__", rep.series().get(5).key());
		assertEquals(8, rep.total());
	}

	@Test
	void customHourlyRangeLimitedToHoursGetsOneBucketPerHourPerDay() {
		var svc = service(List.of());
		var w = svc.window(AuditActivityService.Span.CUSTOM, TODAY.minusDays(1), TODAY, TODAY, true, 9, 11);
		assertTrue(w.hourly);
		assertEquals(6, w.buckets());
		assertEquals("2026-06-14T09:00", w.starts.get(0));
		assertEquals("2026-06-14T10:00", w.ends.get(0));
		assertEquals(0, w.bucketOf(at(TODAY.minusDays(1), 9)));
		assertEquals(5, w.bucketOf(at(TODAY, 11)));
		assertEquals(-1, w.bucketOf(at(TODAY, 12)));
		assertEquals(-1, w.bucketOf(at(TODAY, 8)));
	}

	@Test
	void hourlyIsIgnoredBeyondThreeDays() {
		var w = service(List.of()).window(AuditActivityService.Span.CUSTOM, TODAY.minusDays(3), TODAY, TODAY, true, 0, 23);
		assertFalse(w.hourly);
		assertEquals(4, w.buckets());
	}

	@Test
	void todayWithHourRangeOnlyCountsThoseHours() {
		var rep = service(sample()).report(AuditActivityService.Span.TODAY, null, null,
				AuditActivityService.Dimension.EVENT, AuditActivityService.Dimension.CHANNEL, false, Set.of(), TODAY, true, 12, 18);
		assertEquals(7, rep.labels().size());
		assertEquals(1, rep.total());
	}
}
