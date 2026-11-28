package io.digisic.bank.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.repository.AccountTransactionRepository;

/*
 * Builds account statements (opening/closing balance, totals and running balance)
 * for a date range, and renders them as spreadsheet-safe CSV.
 */
@Service
public class StatementService {

	public static final int MAX_RANGE_DAYS = 366;
	private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_LOCAL_DATE;

	@Autowired
	private AccountService accountService;

	@Autowired
	private AccountTransactionRepository transactionRepository;

	public static class StatementException extends RuntimeException {
		private static final long serialVersionUID = 1L;
		public StatementException(String message) { super(message); }
	}

	public static class Line {
		private final Date date;
		private final Long transactionNumber;
		private final String description;
		private final String type;
		private final String category;
		private final BigDecimal amount;
		private final BigDecimal balance;

		Line(Date date, Long transactionNumber, String description, String type, String category, BigDecimal amount,
				BigDecimal balance) {
			this.date = date;
			this.transactionNumber = transactionNumber;
			this.description = description;
			this.type = type;
			this.category = category;
			this.amount = amount;
			this.balance = balance;
		}

		public Date getDate() { return date; }
		public Long getTransactionNumber() { return transactionNumber; }
		public String getDescription() { return description; }
		public String getType() { return type; }
		public String getCategory() { return category; }
		public BigDecimal getAmount() { return amount; }
		public BigDecimal getBalance() { return balance; }
	}

	public static class Statement {
		private Account account;
		private LocalDate from;
		private LocalDate to;
		private BigDecimal openingBalance;
		private BigDecimal totalCredits;
		private BigDecimal totalDebits;
		private BigDecimal closingBalance;
		private int creditCount;
		private int debitCount;
		private final List<Line> lines = new ArrayList<>();

		public Account getAccount() { return account; }
		public LocalDate getFrom() { return from; }
		public LocalDate getTo() { return to; }
		public BigDecimal getOpeningBalance() { return openingBalance; }
		public BigDecimal getTotalCredits() { return totalCredits; }
		public BigDecimal getTotalDebits() { return totalDebits; }
		public BigDecimal getClosingBalance() { return closingBalance; }
		public int getCreditCount() { return creditCount; }
		public int getDebitCount() { return debitCount; }
		public List<Line> getLines() { return lines; }
		public String getMaskedAccountNumber() { return maskAccountNumber(account.getAccountNumber()); }
		public String getFromText() { return from.format(ISO); }
		public String getToText() { return to.format(ISO); }
		public Date getFromDate() { return toDate(from); }
		public Date getToDate() { return toDate(to); }
		public boolean isFullMonth() {
			return from.getDayOfMonth() == 1 && to.equals(YearMonth.from(from).atEndOfMonth());
		}
		public String getPeriodLabel() {
			DateTimeFormatter f = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);
			if (isFullMonth()) return from.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))
					+ " (" + from.format(f) + " - " + to.format(f) + ")";
			return from.format(f) + " - " + to.format(f);
		}
		public String getPeriodKey() {
			return isFullMonth() ? YearMonth.from(from).toString() : from.format(ISO) + "_to_" + to.format(ISO);
		}
		public String getCsvFilename() {
			return "statement-" + getMaskedAccountNumber() + "-" + getPeriodKey() + ".csv";
		}
	}

	public List<Account> getAccountsForUser(Users user) {
		return accountService.getAllAccounts(user);
	}

	/** Returns the account only if the user owns or co-owns it. */
	public Account findOwnedAccount(Users user, Long accountId) {
		if (accountId == null) return null;
		for (Account a : accountService.getAllAccounts(user)) {
			if (a.getId().equals(accountId)) return a;
		}
		return null;
	}

	/** Parses and validates the requested period. A month (yyyy-MM) takes precedence over from/to. */
	public static LocalDate[] resolvePeriod(String month, String fromText, String toText) {
		LocalDate from;
		LocalDate to;
		if (month != null && !month.isBlank()) {
			try {
				YearMonth ym = YearMonth.parse(month.trim());
				from = ym.atDay(1);
				to = ym.atEndOfMonth();
			} catch (RuntimeException e) {
				throw new StatementException("Please choose a valid statement month.");
			}
		} else {
			if (fromText == null || fromText.isBlank() || toText == null || toText.isBlank()) {
				throw new StatementException("Please choose both a start date and an end date.");
			}
			try {
				from = LocalDate.parse(fromText.trim(), ISO);
				to = LocalDate.parse(toText.trim(), ISO);
			} catch (RuntimeException e) {
				throw new StatementException("Please enter dates in the format YYYY-MM-DD.");
			}
		}
		if (from.isAfter(to)) {
			throw new StatementException("The start date must be on or before the end date.");
		}
		if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_RANGE_DAYS) {
			throw new StatementException("A statement can cover at most " + MAX_RANGE_DAYS + " days.");
		}
		return new LocalDate[] { from, to };
	}

	public Statement build(Account account, LocalDate from, LocalDate to) {
		Date start = toDate(from);
		Date endExclusive = toDate(to.plusDays(1));

		List<AccountTransaction> all = transactionRepository.findAllByAccount(account);
		all.sort(Comparator.comparing(AccountTransaction::getTransactionDate, Comparator.nullsFirst(Comparator.naturalOrder()))
				.thenComparing(AccountTransaction::getTransactionNumber, Comparator.nullsFirst(Comparator.naturalOrder()))
				.thenComparing(AccountTransaction::getId, Comparator.nullsFirst(Comparator.naturalOrder())));

		// Work backwards from the current balance so the result is consistent with it.
		BigDecimal current = nz(account.getCurrentBalance());
		BigDecimal sinceStart = BigDecimal.ZERO;
		List<AccountTransaction> inRange = new ArrayList<>();
		for (AccountTransaction t : all) {
			Date d = t.getTransactionDate();
			if (d == null || d.before(start)) continue;
			sinceStart = sinceStart.add(nz(t.getAmount()));
			if (d.before(endExclusive)) inRange.add(t);
		}

		Statement s = new Statement();
		s.account = account;
		s.from = from;
		s.to = to;
		s.openingBalance = current.subtract(sinceStart).setScale(2, java.math.RoundingMode.HALF_UP);
		BigDecimal credits = BigDecimal.ZERO;
		BigDecimal debits = BigDecimal.ZERO;
		BigDecimal running = s.openingBalance;
		for (AccountTransaction t : inRange) {
			BigDecimal amt = nz(t.getAmount()).setScale(2, java.math.RoundingMode.HALF_UP);
			if (amt.signum() >= 0) { credits = credits.add(amt); s.creditCount++; }
			else { debits = debits.add(amt.negate()); s.debitCount++; }
			running = running.add(amt);
			s.lines.add(new Line(t.getTransactionDate(), t.getTransactionNumber(), t.getDescription(),
					t.getTransactionType() == null ? "" : t.getTransactionType().getName(),
					t.getTransactionCategory() == null ? "" : t.getTransactionCategory().getName(), amt, running));
		}
		s.totalCredits = credits.setScale(2);
		s.totalDebits = debits.setScale(2);
		s.closingBalance = running;
		return s;
	}

	public String toCsv(Statement s) {
		StringBuilder sb = new StringBuilder();
		DateTimeFormatter df = ISO;
		sb.append("Date,Transaction Number,Description,Type,Category,Amount,Balance\r\n");
		for (Line l : s.getLines()) {
			String date = l.getDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate().format(df);
			sb.append(date).append(',')
			  .append(l.getTransactionNumber() == null ? "" : l.getTransactionNumber().toString()).append(',')
			  .append(textCell(l.getDescription())).append(',')
			  .append(textCell(l.getType())).append(',')
			  .append(textCell(l.getCategory())).append(',')
			  .append(l.getAmount().toPlainString()).append(',')
			  .append(l.getBalance().toPlainString()).append("\r\n");
		}
		return sb.toString();
	}

	/** Neutralises spreadsheet formulas, then applies RFC 4180 quoting. Only for text cells. */
	public static String textCell(String value) {
		if (value == null || value.isEmpty()) return "";
		String v = value;
		char c = v.charAt(0);
		if (c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r') {
			v = "'" + v;
		}
		if (v.indexOf(',') >= 0 || v.indexOf('"') >= 0 || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0
				|| !v.equals(v.trim())) {
			v = "\"" + v.replace("\"", "\"\"") + "\"";
		}
		return v;
	}

	public static String maskAccountNumber(Long accountNumber) {
		String n = accountNumber == null ? "" : accountNumber.toString();
		String last4 = n.length() <= 4 ? n : n.substring(n.length() - 4);
		return "XXXX" + last4;
	}

	/** First day of each of the last 12 months, newest first. */
	public static List<YearMonth> recentMonths() {
		List<YearMonth> months = new ArrayList<>();
		YearMonth now = YearMonth.now();
		for (int i = 0; i < 12; i++) months.add(now.minusMonths(i));
		return months;
	}

	private static Date toDate(LocalDate d) {
		return Date.from(d.atStartOfDay(ZoneId.systemDefault()).toInstant());
	}

	private static BigDecimal nz(BigDecimal v) {
		return v == null ? BigDecimal.ZERO : v;
	}
}
