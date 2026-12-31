package io.digisic.bank.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.BillPayment;
import io.digisic.bank.model.Payee;
import io.digisic.bank.model.ScheduledPayment;
import io.digisic.bank.model.ScheduledPayment.Frequency;
import io.digisic.bank.model.TransactionCategory;
import io.digisic.bank.model.enums.NotificationType;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.repository.BillPaymentRepository;
import io.digisic.bank.repository.PayeeRepository;
import io.digisic.bank.repository.ScheduledPaymentRepository;
import io.digisic.bank.util.Constants;
import io.digisic.bank.util.MoneyInput;

/*
 * Bill Pay: saved payees plus one-time and recurring payments from a checking account.
 * Payments dated today run immediately; later ones are run by BillPayScheduler.
 */
@Service
public class BillPayService implements UserDataCleanup {

	private static final Logger LOG = LoggerFactory.getLogger(BillPayService.class);

	public static final BigDecimal MAX_PAYMENT = new BigDecimal("25000");
	public static final int MAX_NAME_LENGTH = 60;
	public static final int MAX_MEMO_LENGTH = 60;
	public static final int MAX_DAYS_AHEAD = 365;
	private static final Pattern REFERENCE = Pattern.compile("[A-Za-z0-9-]{4,30}");

	@Autowired private PayeeRepository payeeRepository;
	@Autowired private ScheduledPaymentRepository scheduledRepository;
	@Autowired private BillPaymentRepository historyRepository;
	@Autowired private AccountService accountService;
	@Autowired private AuditService auditService;
	@Autowired private io.digisic.bank.feature.FeatureFlagService featureFlags;
	@Autowired private UserService userService;
	@Autowired private NotificationService notificationService;

	/* ---------- view model ---------- */

	public static class ScheduleView {
		private final ScheduledPayment payment;
		private final String payeeName;
		private final Account account;

		ScheduleView(ScheduledPayment payment, String payeeName, Account account) {
			this.payment = payment;
			this.payeeName = payeeName;
			this.account = account;
		}

		public ScheduledPayment getPayment() { return payment; }
		public String getPayeeName() { return payeeName; }
		public Account getAccount() { return account; }
		public String getAccountLabel() {
			return account == null ? "Account unavailable"
					: account.getName() + " (…" + String.format("%04d", account.getAccountNumber() % 10000) + ")";
		}
		public String getStatusPill() {
			switch (payment.getStatus()) {
				case ACTIVE: return "info";
				case COMPLETED: return "success";
				case FAILED: return "danger";
				default: return "";
			}
		}
	}

	public static class Summary {
		private final int activeCount;
		private final BigDecimal dueNext30Days;
		private final BigDecimal paidThisMonth;

		Summary(int activeCount, BigDecimal dueNext30Days, BigDecimal paidThisMonth) {
			this.activeCount = activeCount;
			this.dueNext30Days = dueNext30Days;
			this.paidThisMonth = paidThisMonth;
		}

		public int getActiveCount() { return activeCount; }
		public BigDecimal getDueNext30Days() { return dueNext30Days; }
		public BigDecimal getPaidThisMonth() { return paidThisMonth; }
	}

	/* ---------- payees ---------- */

	public List<Payee> getPayees(Users user) {
		return payeeRepository.findByUsernameOrderByNameAsc(user.getUsername());
	}

	@Transactional
	public Payee addPayee(Users user, String nameRaw, String referenceRaw, String categoryCode) {
		String name = nameRaw == null ? "" : nameRaw.trim();
		if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
			throw new IllegalArgumentException("Payee name must be between 1 and " + MAX_NAME_LENGTH + " characters.");
		}
		String reference = referenceRaw == null ? "" : referenceRaw.trim();
		if (!REFERENCE.matcher(reference).matches()) {
			throw new IllegalArgumentException("Account number with payee must be 4–30 letters, digits or dashes.");
		}
		TransactionCategory category = categoryCode == null ? null
				: accountService.getTransactionCategoryByCode(categoryCode.trim());
		if (category == null || Constants.ACCT_TRAN_CAT_INC_CODE.equals(category.getCode())) {
			throw new IllegalArgumentException("Please choose a valid spending category.");
		}
		for (Payee p : getPayees(user)) {
			if (p.getName().equalsIgnoreCase(name) && p.getAccountReference().equalsIgnoreCase(reference)) {
				throw new IllegalArgumentException("You already have a payee \"" + p.getName() + "\" with that account number.");
			}
		}

		Payee payee = new Payee();
		payee.setUsername(user.getUsername());
		payee.setName(name);
		payee.setAccountReference(reference);
		payee.setCategoryCode(category.getCode());
		payee.setCreatedDate(new Date());
		payee = payeeRepository.save(payee);
		auditService.record(AuditService.BILL_PAY, "payee:" + payee.getId(),
				"Added payee '" + name + "' (" + payee.getMaskedReference() + ")");
		return payee;
	}

	@Transactional
	public Payee deletePayee(Users user, Long payeeId) {
		Payee payee = requirePayee(user, payeeId);
		if (scheduledRepository.countByPayeeIdAndStatus(payee.getId(), ScheduledPayment.Status.ACTIVE) > 0) {
			throw new IllegalArgumentException("\"" + payee.getName()
					+ "\" has scheduled payments. Cancel them before deleting the payee.");
		}
		payeeRepository.delete(payee);
		auditService.record(AuditService.BILL_PAY, "payee:" + payee.getId(), "Deleted payee '" + payee.getName() + "'");
		return payee;
	}

	/* ---------- scheduled payments ---------- */

	public List<ScheduleView> getSchedules(Users user) {
		Map<Long, String> payeeNames = new HashMap<>();
		for (Payee p : getPayees(user)) payeeNames.put(p.getId(), p.getName());
		Map<Long, Account> accounts = new HashMap<>();
		for (Account a : accountService.getCheckingAccounts(user)) accounts.put(a.getId(), a);

		List<ScheduleView> views = new ArrayList<>();
		for (ScheduledPayment s : scheduledRepository.findByUsernameOrderByCreatedDateDesc(user.getUsername())) {
			views.add(new ScheduleView(s, payeeNames.getOrDefault(s.getPayeeId(), "Deleted payee"), accounts.get(s.getFromAccountId())));
		}
		// Active payments first, soonest due first; then the rest, newest first.
		views.sort(Comparator.comparing((ScheduleView v) -> !v.getPayment().isActive())
				.thenComparing(v -> v.getPayment().isActive() ? v.getPayment().getNextPaymentDate() : LocalDate.MAX));
		return views;
	}

	public List<BillPayment> getHistory(Users user) {
		return historyRepository.findTop20ByUsernameOrderByPaymentDateDescIdDesc(user.getUsername());
	}

	public Summary getSummary(Users user) {
		LocalDate today = LocalDate.now();
		LocalDate horizon = today.plusDays(30);
		int active = 0;
		BigDecimal due = BigDecimal.ZERO;
		for (ScheduledPayment s : scheduledRepository.findByUsernameOrderByCreatedDateDesc(user.getUsername())) {
			if (!s.isActive()) continue;
			active++;
			for (LocalDate d = s.getNextPaymentDate(); d != null && !d.isAfter(horizon);
					d = s.getFrequency().next(d, s.getAnchorDay())) {
				due = due.add(s.getAmount());
			}
		}
		BigDecimal paid = BigDecimal.ZERO;
		LocalDate monthStart = today.withDayOfMonth(1);
		for (BillPayment p : getHistory(user)) {
			if (p.isPaid() && !toLocalDate(p.getPaymentDate()).isBefore(monthStart)) paid = paid.add(p.getAmount());
		}
		return new Summary(active, due, paid);
	}

	/*
	 * Schedules a payment. A payment dated today is attempted immediately; the returned
	 * schedule's status / lastResult tell the caller whether it went through.
	 */
	@Transactional
	public ScheduledPayment schedulePayment(Users user, Long payeeId, Long fromAccountId, String amountRaw,
											String dateRaw, String frequencyRaw, String memoRaw) {
		Payee payee = requirePayee(user, payeeId);
		Account from = requireOwnedChecking(user, fromAccountId);
		BigDecimal amount = MoneyInput.parse(amountRaw, "Payment amount", MAX_PAYMENT);

		Frequency frequency;
		try {
			frequency = Frequency.valueOf(frequencyRaw == null ? "" : frequencyRaw.trim());
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("Please choose how often to pay.");
		}

		if (frequency != Frequency.ONCE && !featureFlags.isEnabled(user.getUsername(), "recurring-payments")) {
			throw new IllegalArgumentException("Recurring payments are switched off for your profile. Choose 'One time' or switch the feature on from the profile menu.");
		}

		LocalDate today = LocalDate.now();
		LocalDate date;
		if (dateRaw == null || dateRaw.isBlank()) {
			date = today;
		} else {
			try {
				date = LocalDate.parse(dateRaw.trim());
			} catch (DateTimeParseException e) {
				throw new IllegalArgumentException("Payment date must be a valid date (YYYY-MM-DD).");
			}
		}
		if (date.isBefore(today)) {
			throw new IllegalArgumentException("Payment date can't be in the past.");
		}
		if (date.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
			throw new IllegalArgumentException("Payment date must be within the next " + MAX_DAYS_AHEAD + " days.");
		}

		String memo = memoRaw == null ? null : memoRaw.trim();
		if (memo != null && memo.length() > MAX_MEMO_LENGTH) {
			throw new IllegalArgumentException("Memo can be at most " + MAX_MEMO_LENGTH + " characters.");
		}

		ScheduledPayment s = new ScheduledPayment();
		s.setUsername(user.getUsername());
		s.setPayeeId(payee.getId());
		s.setFromAccountId(from.getId());
		s.setAmount(amount);
		s.setFrequency(frequency);
		s.setAnchorDay(date.getDayOfMonth());
		s.setNextPaymentDate(date);
		s.setMemo(memo == null || memo.isEmpty() ? null : memo);
		s.setStatus(ScheduledPayment.Status.ACTIVE);
		s.setCreatedDate(new Date());
		s = scheduledRepository.save(s);

		auditService.record(AuditService.BILL_PAY, "schedule:" + s.getId(),
				"Scheduled " + frequency.getLabel().toLowerCase() + " payment of $" + amount + " to '" + payee.getName()
				+ "' from account " + from.getAccountNumber() + " starting " + date);

		if (!date.isAfter(today)) {
			execute(s, today, false);
		}
		return s;
	}

	@Transactional
	public ScheduledPayment cancel(Users user, Long scheduleId) {
		ScheduledPayment s = scheduleId == null ? null
				: scheduledRepository.findByIdAndUsername(scheduleId, user.getUsername()).orElse(null);
		if (s == null) {
			throw new IllegalArgumentException("Scheduled payment not found.");
		}
		if (!s.isActive()) {
			throw new IllegalArgumentException("Only active scheduled payments can be cancelled.");
		}
		s.setStatus(ScheduledPayment.Status.CANCELLED);
		s.setNextPaymentDate(null);
		s.setLastResult("Cancelled by customer");
		s = scheduledRepository.save(s);
		auditService.record(AuditService.BILL_PAY, "schedule:" + s.getId(), "Cancelled scheduled payment");
		return s;
	}

	/* ---------- processing ---------- */

	public List<Long> findDuePaymentIds(LocalDate today) {
		List<Long> ids = new ArrayList<>();
		for (ScheduledPayment s : scheduledRepository.findByStatusAndNextPaymentDateLessThanEqual(ScheduledPayment.Status.ACTIVE, today)) {
			ids.add(s.getId());
		}
		return ids;
	}

	/* Runs one due payment in its own transaction (called by the scheduler per payment). */
	@Transactional
	public void processDuePayment(Long scheduleId, LocalDate today) {
		scheduledRepository.findById(scheduleId)
				.filter(s -> s.isActive() && s.getNextPaymentDate() != null && !s.getNextPaymentDate().isAfter(today))
				.filter(s -> s.getFrequency() == Frequency.ONCE || featureFlags.isEnabled(s.getUsername(), "recurring-payments"))
				.ifPresent(s -> execute(s, today, true));
	}

	/* Runs every payment that is due today or earlier; used by the scheduler and the "run now" buttons. Returns how many were attempted. */
	public int runDuePayments(LocalDate today) {
		int n = 0;
		for (Long id : findDuePaymentIds(today)) {
			try { self().processDuePayment(id, today); n++; }
			catch (RuntimeException e) { LOG.warn("Bill pay schedule {} could not be processed: {}", id, e.getMessage()); }
		}
		return n;
	}

	/* Demo helper: runs the due payments of one user only. */
	public int runDueForUser(String username, LocalDate today) {
		int n = 0;
		for (ScheduledPayment s : scheduledRepository.findByStatusAndNextPaymentDateLessThanEqual(ScheduledPayment.Status.ACTIVE, today)) {
			if (!username.equals(s.getUsername())) continue;
			try { self().processDuePayment(s.getId(), today); n++; }
			catch (RuntimeException e) { LOG.warn("Bill pay schedule {} could not be processed: {}", s.getId(), e.getMessage()); }
		}
		return n;
	}

	/* Demo helper: makes all of a user's active schedules due today so the scheduler (or "run now") picks them up. */
	@Transactional
	public int makeDueNow(String username) {
		int n = 0;
		LocalDate today = LocalDate.now();
		for (ScheduledPayment s : scheduledRepository.findByStatusAndNextPaymentDateLessThanEqual(ScheduledPayment.Status.ACTIVE, today.plusYears(2))) {
			if (!username.equals(s.getUsername()) || s.getNextPaymentDate() == null) continue;
			s.setNextPaymentDate(today);
			scheduledRepository.save(s);
			n++;
		}
		return n;
	}

	@Autowired @org.springframework.context.annotation.Lazy private BillPayService selfProxy;
	private BillPayService self() { return selfProxy; }

	/* notifyUser: true for scheduler runs; pay-now results are already shown on the page. */
	private void execute(ScheduledPayment s, LocalDate today, boolean notifyUser) {
		Payee payee = payeeRepository.findById(s.getPayeeId()).orElse(null);
		Account from = accountService.getAccountById(s.getFromAccountId());

		String failure = null;
		if (payee == null) {
			failure = "Payee no longer exists";
		} else if (from == null) {
			failure = "Funding account no longer exists";
		} else if (from.getCurrentBalance().compareTo(s.getAmount()) < 0) {
			failure = "Insufficient funds in " + from.getName();
		}

		BillPayment record = new BillPayment();
		record.setUsername(s.getUsername());
		record.setScheduledPaymentId(s.getId());
		record.setPayeeName(payee == null ? "Deleted payee" : payee.getName());
		record.setFromAccountId(s.getFromAccountId());
		record.setAmount(s.getAmount());
		record.setPaymentDate(new Date());

		if (failure == null) {
			AccountTransaction tx = new AccountTransaction();
			tx.setAmount(s.getAmount());
			tx.setTransactionDate(new Date());
			tx.setDescription("Bill Pay - " + payee.getName() + " " + payee.getMaskedReference()
					+ (s.getMemo() != null ? " - " + s.getMemo() : ""));
			tx.setTransactionCategory(accountService.getTransactionCategoryByCode(payee.getCategoryCode()));
			tx.setTransactionType(accountService.getTransactionTypeByCode(Constants.ACCT_TRAN_TYPE_PAYMENT_CODE));
			accountService.debitTransaction(from, tx);

			record.setStatus(BillPayment.Status.PAID);
			record.setTransactionNumber(tx.getTransactionNumber());
			record.setMessage("Paid from " + from.getName());
			s.setPaymentsMade(s.getPaymentsMade() + 1);
			s.setLastPaymentDate(today);
			s.setLastResult("Paid $" + money(s.getAmount()) + " on " + today);
		} else {
			record.setStatus(BillPayment.Status.FAILED);
			record.setMessage(failure);
			s.setLastResult("Failed on " + today + ": " + failure);
		}
		historyRepository.save(record);

		boolean unrecoverable = payee == null || from == null;
		if (s.getFrequency() == Frequency.ONCE || unrecoverable) {
			s.setStatus(failure == null ? ScheduledPayment.Status.COMPLETED : ScheduledPayment.Status.FAILED);
			s.setNextPaymentDate(null);
		} else {
			// Skip any occurrences missed while the application was down.
			LocalDate next = s.getFrequency().next(s.getNextPaymentDate(), s.getAnchorDay());
			while (!next.isAfter(today)) {
				next = s.getFrequency().next(next, s.getAnchorDay());
			}
			s.setNextPaymentDate(next);
		}
		scheduledRepository.save(s);

		auditService.record(s.getUsername(), AuditService.BILL_PAY, "schedule:" + s.getId(),
				(failure == null ? "Paid $" : "Payment failed for $") + s.getAmount() + " to '" + record.getPayeeName() + "'"
				+ (failure == null ? "" : ": " + failure), failure == null);
		if (notifyUser) {
			Users owner = userService.findByUsername(s.getUsername());
			if (owner != null) {
				notificationService.notify(owner, NotificationType.BILL_PAY, failure == null
						? "Bill Pay: $" + money(s.getAmount()) + " paid to " + record.getPayeeName() + " from " + from.getName()
						: "Bill Pay to " + record.getPayeeName() + " for $" + money(s.getAmount()) + " failed: " + failure, "/billpay");
			}
		}
		LOG.debug("Bill pay schedule {} processed: {}", s.getId(), s.getLastResult());
	}

	@Override
	@Transactional
	public void deleteUserData(Users user) {
		historyRepository.deleteByUsername(user.getUsername());
		scheduledRepository.deleteByUsername(user.getUsername());
		payeeRepository.deleteByUsername(user.getUsername());
	}

	/* ---------- helpers ---------- */

	private Payee requirePayee(Users user, Long payeeId) {
		return (payeeId == null ? java.util.Optional.<Payee>empty()
				: payeeRepository.findByIdAndUsername(payeeId, user.getUsername()))
				.orElseThrow(() -> new IllegalArgumentException("Please choose one of your payees."));
	}

	private Account requireOwnedChecking(Users user, Long accountId) {
		if (accountId != null) {
			for (Account a : accountService.getCheckingAccounts(user)) {
				if (a.getId().equals(accountId)) return a;
			}
		}
		throw new IllegalArgumentException("Please choose one of your checking accounts.");
	}

	private static LocalDate toLocalDate(Date d) {
		return d.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
	}

	static String money(BigDecimal v) {
		return String.format("%,.2f", v.setScale(2, RoundingMode.HALF_UP));
	}
}
