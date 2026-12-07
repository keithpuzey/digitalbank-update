package io.digisic.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.digisic.bank.model.ScheduledPayment;
import io.digisic.bank.service.RecurringChargeService.Charge;
import io.digisic.bank.service.RecurringChargeService.Frequency;
import io.digisic.bank.service.RecurringChargeService.RecurringCharge;

class RecurringChargeDetectionTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

	private static Charge charge(String description, LocalDate date, String amount) {
		return new Charge(1L, description, date, new BigDecimal(amount), "Entertainment", "Checking");
	}

	@Test
	void detectsMonthlySubscriptionAcrossReferenceNumbersAndMonthLengths() {
		List<Charge> charges = new ArrayList<>(List.of(
				charge("NETFLIX #8812", LocalDate.of(2026, 8, 31), "15.49"),
				charge("Netflix 4415", LocalDate.of(2026, 9, 30), "15.49"),
				charge("Netflix", LocalDate.of(2026, 10, 31), "15.49"),
				charge("Netflix", LocalDate.of(2026, 11, 30), "15.49"),
				charge("Whole Foods", LocalDate.of(2026, 11, 2), "88.10")));

		List<RecurringCharge> found = RecurringChargeService.detect(charges, TODAY);

		assertEquals(1, found.size());
		RecurringCharge netflix = found.get(0);
		assertEquals(Frequency.MONTHLY, netflix.getFrequency());
		assertEquals(4, netflix.getOccurrences());
		assertEquals(LocalDate.of(2026, 12, 30), netflix.getNextExpectedDate());
		assertEquals(new BigDecimal("185.88"), netflix.getAnnualCost());
		assertTrue(netflix.isActive());
		assertFalse(netflix.isPriceIncreased());
	}

	@Test
	void flagsPriceIncreaseAndDetectsWeekly() {
		List<Charge> charges = List.of(
				charge("Hulu", LocalDate.of(2026, 9, 20), "14.99"),
				charge("Hulu", LocalDate.of(2026, 10, 20), "14.99"),
				charge("Hulu", LocalDate.of(2026, 11, 20), "17.99"),
				charge("Corner Coffee", LocalDate.of(2026, 11, 16), "4.50"),
				charge("Corner Coffee", LocalDate.of(2026, 11, 23), "4.75"),
				charge("Corner Coffee", LocalDate.of(2026, 11, 30), "4.50"),
				charge("Corner Coffee", LocalDate.of(2026, 12, 7), "4.50"));

		List<RecurringCharge> found = RecurringChargeService.detect(charges, TODAY);

		RecurringCharge hulu = found.stream().filter(c -> c.getName().equals("Hulu")).findFirst().orElseThrow();
		assertTrue(hulu.isPriceIncreased());
		assertEquals(new BigDecimal("3.00"), hulu.getPriceChange());
		RecurringCharge coffee = found.stream().filter(c -> c.getName().equals("Corner Coffee")).findFirst().orElseThrow();
		assertEquals(Frequency.WEEKLY, coffee.getFrequency());
	}

	@Test
	void ignoresIrregularOrInconsistentChargesAndMarksStoppedOnes() {
		List<Charge> charges = List.of(
				// irregular timing
				charge("Shell", LocalDate.of(2026, 10, 1), "50.00"),
				charge("Shell", LocalDate.of(2026, 10, 9), "50.00"),
				charge("Shell", LocalDate.of(2026, 11, 20), "50.00"),
				// regular timing but wildly different amounts
				charge("Amazon", LocalDate.of(2026, 9, 3), "12.00"),
				charge("Amazon", LocalDate.of(2026, 10, 3), "240.00"),
				charge("Amazon", LocalDate.of(2026, 11, 3), "35.00"),
				// regular monthly charge that stopped in the summer
				charge("Peloton", LocalDate.of(2026, 5, 8), "12.99"),
				charge("Peloton", LocalDate.of(2026, 6, 8), "12.99"),
				charge("Peloton", LocalDate.of(2026, 7, 8), "12.99"),
				// only two occurrences
				charge("Spotify", LocalDate.of(2026, 10, 12), "10.99"),
				charge("Spotify", LocalDate.of(2026, 11, 12), "10.99"));

		List<RecurringCharge> found = RecurringChargeService.detect(charges, TODAY);

		assertEquals(1, found.size());
		assertEquals("Peloton", found.get(0).getName());
		assertFalse(found.get(0).isActive());
	}

	@Test
	void monthlyBillPayKeepsItsDayOfMonth() {
		ScheduledPayment.Frequency monthly = ScheduledPayment.Frequency.MONTHLY;
		LocalDate feb = monthly.next(LocalDate.of(2027, 1, 31), 31);
		assertEquals(LocalDate.of(2027, 2, 28), feb);
		assertEquals(LocalDate.of(2027, 3, 31), monthly.next(feb, 31));
		assertEquals(LocalDate.of(2026, 12, 21), ScheduledPayment.Frequency.BIWEEKLY.next(LocalDate.of(2026, 12, 7), 7));
		assertEquals(null, ScheduledPayment.Frequency.ONCE.next(LocalDate.of(2026, 12, 7), 7));
	}
}
