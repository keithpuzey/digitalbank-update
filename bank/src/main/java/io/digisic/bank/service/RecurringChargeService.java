package io.digisic.bank.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.repository.InsightsTransactionRepository;
import io.digisic.bank.util.Constants;

/*
 * Finds subscriptions and other repeating charges in a user's debits: the same merchant
 * (description with numbers and references stripped) charged at least MIN_OCCURRENCES times
 * at a regular weekly, bi-weekly, monthly or quarterly interval for a similar amount.
 */
@Service
public class RecurringChargeService {

	public static final int LOOKBACK_MONTHS = 12;
	public static final int MIN_OCCURRENCES = 3;
	/* Every charge must be within this fraction of the median amount. */
	public static final BigDecimal AMOUNT_TOLERANCE = new BigDecimal("0.30");

	public enum Frequency {
		WEEKLY("Weekly", 7, 2, 52),
		BIWEEKLY("Every 2 weeks", 14, 3, 26),
		MONTHLY("Monthly", 30, 5, 12),
		QUARTERLY("Quarterly", 91, 10, 4);

		private final String label;
		private final int days;
		private final int toleranceDays;
		private final int perYear;

		Frequency(String label, int days, int toleranceDays, int perYear) {
			this.label = label;
			this.days = days;
			this.toleranceDays = toleranceDays;
			this.perYear = perYear;
		}

		public String getLabel() { return label; }
		public int getPerYear() { return perYear; }

		boolean matches(long interval) {
			return Math.abs(interval - days) <= toleranceDays;
		}

		LocalDate next(LocalDate last) {
			switch (this) {
				case MONTHLY: return last.plusMonths(1);
				case QUARTERLY: return last.plusMonths(3);
				default: return last.plusDays(days);
			}
		}

		static Frequency of(long medianInterval) {
			for (Frequency f : values()) {
				if (f.matches(medianInterval)) return f;
			}
			return null;
		}
	}

	/* One debit, reduced to what detection needs. Amount is positive. */
	public static final class Charge {
		final Long transactionId;
		final String description;
		final LocalDate date;
		final BigDecimal amount;
		final String categoryName;
		final String accountName;

		public Charge(Long transactionId, String description, LocalDate date, BigDecimal amount,
					  String categoryName, String accountName) {
			this.transactionId = transactionId;
			this.description = description;
			this.date = date;
			this.amount = amount;
			this.categoryName = categoryName;
			this.accountName = accountName;
		}
	}

	public static final class RecurringCharge {
		private final String name;
		private final String categoryName;
		private final String accountName;
		private final Frequency frequency;
		private final int occurrences;
		private final BigDecimal averageAmount;
		private final BigDecimal lastAmount;
		private final BigDecimal priceChange;
		private final LocalDate firstDate;
		private final LocalDate lastDate;
		private final LocalDate nextExpectedDate;
		private final boolean active;
		private final Long lastTransactionId;

		RecurringCharge(List<Charge> charges, Frequency frequency, LocalDate today) {
			Charge last = charges.get(charges.size() - 1);
			Charge previous = charges.get(charges.size() - 2);
			BigDecimal total = BigDecimal.ZERO;
			for (Charge c : charges) total = total.add(c.amount);

			this.name = last.description;
			this.categoryName = last.categoryName;
			this.accountName = last.accountName;
			this.frequency = frequency;
			this.occurrences = charges.size();
			this.averageAmount = total.divide(BigDecimal.valueOf(charges.size()), 2, RoundingMode.HALF_UP);
			this.lastAmount = last.amount.setScale(2, RoundingMode.HALF_UP);
			this.priceChange = last.amount.subtract(previous.amount).setScale(2, RoundingMode.HALF_UP);
			this.firstDate = charges.get(0).date;
			this.lastDate = last.date;
			this.nextExpectedDate = frequency.next(last.date);
			// Considered stopped once a charge is overdue by more than twice the interval tolerance.
			this.active = !today.isAfter(nextExpectedDate.plusDays(2L * frequency.toleranceDays));
			this.lastTransactionId = last.transactionId;
		}

		public String getName() { return name; }
		public String getCategoryName() { return categoryName; }
		public String getAccountName() { return accountName; }
		public Frequency getFrequency() { return frequency; }
		public int getOccurrences() { return occurrences; }
		public BigDecimal getAverageAmount() { return averageAmount; }
		public BigDecimal getLastAmount() { return lastAmount; }
		public BigDecimal getPriceChange() { return priceChange; }
		public boolean isPriceIncreased() { return priceChange.signum() > 0; }
		public boolean isPriceDecreased() { return priceChange.signum() < 0; }
		public LocalDate getFirstDate() { return firstDate; }
		public LocalDate getLastDate() { return lastDate; }
		public LocalDate getNextExpectedDate() { return nextExpectedDate; }
		public boolean isActive() { return active; }
		public Long getLastTransactionId() { return lastTransactionId; }
		public BigDecimal getAnnualCost() {
			return lastAmount.multiply(BigDecimal.valueOf(frequency.perYear)).setScale(2, RoundingMode.HALF_UP);
		}
		public BigDecimal getMonthlyCost() {
			return getAnnualCost().divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
		}
	}

	public static final class Summary {
		private final List<RecurringCharge> charges;

		Summary(List<RecurringCharge> charges) { this.charges = charges; }

		public List<RecurringCharge> getCharges() { return charges; }
		public long getActiveCount() { return charges.stream().filter(RecurringCharge::isActive).count(); }
		public long getPriceIncreaseCount() {
			return charges.stream().filter(c -> c.isActive() && c.isPriceIncreased()).count();
		}
		public BigDecimal getMonthlyTotal() {
			return charges.stream().filter(RecurringCharge::isActive).map(RecurringCharge::getMonthlyCost)
					.reduce(BigDecimal.ZERO, BigDecimal::add);
		}
		public BigDecimal getAnnualTotal() {
			return charges.stream().filter(RecurringCharge::isActive).map(RecurringCharge::getAnnualCost)
					.reduce(BigDecimal.ZERO, BigDecimal::add);
		}
	}

	@Autowired private InsightsTransactionRepository insightsRepository;
	@Autowired private AccountService accountService;

	@Transactional(readOnly = true)
	public Summary getSummary(Users user) {
		Map<Long, Account> unique = new LinkedHashMap<>();
		for (Account a : accountService.getCheckingAccounts(user)) unique.put(a.getId(), a);
		for (Account a : accountService.getSavingsAccounts(user)) unique.put(a.getId(), a);
		if (unique.isEmpty()) return new Summary(List.of());

		LocalDate today = LocalDate.now();
		Date from = Date.from(YearMonth.from(today).minusMonths(LOOKBACK_MONTHS).atDay(1)
				.atStartOfDay(ZoneId.systemDefault()).toInstant());
		Date to = Date.from(today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant());

		List<Charge> charges = new ArrayList<>();
		for (AccountTransaction t : insightsRepository.findByAccountInAndTransactionDateGreaterThanEqualAndTransactionDateLessThan(
				unique.values(), from, to)) {
			if (t.getAmount() == null || t.getAmount().signum() >= 0 || t.getTransactionDate() == null) continue;
			if (t.getTransactionType() != null && Constants.ACCT_TRAN_TYPE_XFER_CODE.equals(t.getTransactionType().getCode())) continue;
			charges.add(new Charge(t.getId(), t.getDescription(),
					t.getTransactionDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate(),
					t.getAmount().abs(),
					t.getTransactionCategory() == null ? null : t.getTransactionCategory().getName(),
					t.getAccount() == null ? null : t.getAccount().getName()));
		}
		return new Summary(detect(charges, today));
	}

	/* Pure detection over the given debits; active charges first, then by monthly cost. */
	public static List<RecurringCharge> detect(List<Charge> charges, LocalDate today) {
		Map<String, List<Charge>> groups = new LinkedHashMap<>();
		for (Charge c : charges) {
			if (c.description == null || c.amount == null || c.date == null) continue;
			String key = merchantKey(c.description);
			if (key.isEmpty()) continue;
			groups.computeIfAbsent(key, k -> new ArrayList<>()).add(c);
		}

		List<RecurringCharge> result = new ArrayList<>();
		for (List<Charge> group : groups.values()) {
			if (group.size() < MIN_OCCURRENCES) continue;
			group.sort(Comparator.comparing((Charge c) -> c.date));

			List<Long> intervals = new ArrayList<>();
			for (int i = 1; i < group.size(); i++) {
				intervals.add(ChronoUnit.DAYS.between(group.get(i - 1).date, group.get(i).date));
			}
			Frequency frequency = Frequency.of(median(intervals));
			if (frequency == null || !intervals.stream().allMatch(frequency::matches)) continue;
			if (!similarAmounts(group)) continue;

			result.add(new RecurringCharge(group, frequency, today));
		}
		result.sort(Comparator.comparing((RecurringCharge r) -> !r.isActive())
				.thenComparing(RecurringCharge::getMonthlyCost, Comparator.reverseOrder()));
		return result;
	}

	/* "Netflix #8812", "NETFLIX 4415" and "Bill Pay - Comcast …0044" -> "netflix", "netflix", "bill pay comcast". */
	static String merchantKey(String description) {
		return description.toLowerCase(Locale.ROOT)
				.replaceAll("[0-9…#*]+", " ")
				.replaceAll("[^a-z&' ]+", " ")
				.replaceAll("\\s+", " ")
				.trim();
	}

	private static boolean similarAmounts(List<Charge> group) {
		List<BigDecimal> amounts = new ArrayList<>();
		for (Charge c : group) amounts.add(c.amount);
		Collections.sort(amounts);
		BigDecimal median = amounts.get(amounts.size() / 2);
		BigDecimal allowed = median.multiply(AMOUNT_TOLERANCE);
		for (BigDecimal a : amounts) {
			if (a.subtract(median).abs().compareTo(allowed) > 0) return false;
		}
		return true;
	}

	private static long median(List<Long> values) {
		List<Long> sorted = new ArrayList<>(values);
		Collections.sort(sorted);
		return sorted.get(sorted.size() / 2);
	}
}
