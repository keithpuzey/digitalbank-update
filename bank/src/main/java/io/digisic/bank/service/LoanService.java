package io.digisic.bank.service;

import io.digisic.bank.model.enums.NotificationType;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.AccountType;
import io.digisic.bank.model.LoanApplication;
import io.digisic.bank.model.LoanApplicationForm;
import io.digisic.bank.model.LoanProduct;
import io.digisic.bank.model.UserProfile;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.repository.AccountRepository;
import io.digisic.bank.repository.AccountStandingRepository;
import io.digisic.bank.repository.AccountTransactionRepository;
import io.digisic.bank.repository.LoanApplicationRepository;
import io.digisic.bank.util.Constants;

/*
 * Loan origination, decisioning, funding and repayment.
 *
 * Balance convention: a loan Account's currentBalance is the principal still owed,
 * stored as a POSITIVE number (openingBalance = original principal). The loan ledger
 * records the advance as a positive transaction and each repayment as a negative one,
 * so runningBalance always equals the amount outstanding. Demo simplification: interest
 * is not accrued between payments - payments reduce the outstanding principal 1:1.
 */
@Service
@Transactional
public class LoanService implements UserDataCleanup {

	public static final String LOAN_CATEGORY = "LON";
	public static final String PERSONAL = "PLN";
	public static final String AUTO = "AUT";
	public static final String MORTGAGE = "MRG";
	public static final double PERSONAL_DEFAULT_RATE = 8.99;

	public static final double DTI_APPROVE_MAX = 36.0;
	public static final double DTI_REVIEW_MAX = 45.0;
	public static final BigDecimal REVIEW_AMOUNT = new BigDecimal("250000");

	private static final String STANDING_PAID = "A2";
	private static final BigDecimal MAX_INCOME = new BigDecimal("100000000");
	private static final BigDecimal MAX_DEBTS = new BigDecimal("10000000");

	public static final Map<String, String> EMPLOYMENT_STATUSES = new LinkedHashMap<>();
	static {
		EMPLOYMENT_STATUSES.put("EMPLOYED", "Employed full-time");
		EMPLOYMENT_STATUSES.put("PART_TIME", "Employed part-time");
		EMPLOYMENT_STATUSES.put("SELF_EMPLOYED", "Self-employed");
		EMPLOYMENT_STATUSES.put("RETIRED", "Retired");
		EMPLOYMENT_STATUSES.put("STUDENT", "Student");
		EMPLOYMENT_STATUSES.put("UNEMPLOYED", "Not currently employed");
	}

	@Autowired private AccountService accountService;
	@Autowired private UserService userService;
	@Autowired private AuditService auditService;
	@Autowired private LoanApplicationRepository applicationRepository;
	@Autowired private AccountRepository accountRepository;
	@Autowired private AccountTransactionRepository transactionRepository;
	@Autowired private AccountStandingRepository standingRepository;

	/* ------------------------------------------------------------------ products */

	public List<LoanProduct> getProducts() {
		return Arrays.asList(getProduct(PERSONAL), getProduct(AUTO), getProduct(MORTGAGE));
	}

	public LoanProduct getProduct(String code) {
		if (code == null) return null;
		switch (code) {
			case PERSONAL:
				return new LoanProduct(PERSONAL, "Personal Loan", "fa-user", "Consolidate debt or fund a big purchase",
						new BigDecimal("1000"), new BigDecimal("50000"), 12, 60, new BigDecimal("10000"), 36, rateFor(PERSONAL, PERSONAL_DEFAULT_RATE));
			case AUTO:
				return new LoanProduct(AUTO, "Auto Loan", "fa-car", "New or used vehicles at a low fixed rate",
						new BigDecimal("5000"), new BigDecimal("100000"), 24, 84, new BigDecimal("25000"), 60, rateFor(AUTO, 4.21));
			case MORTGAGE:
				return new LoanProduct(MORTGAGE, "Mortgage Loan", "fa-home", "Buy a home or refinance with a fixed rate",
						new BigDecimal("50000"), new BigDecimal("1500000"), 120, 360, new BigDecimal("200000"), 360, rateFor(MORTGAGE, 4.70));
			default:
				return null;
		}
	}

	private double rateFor(String code, double fallback) {
		AccountType type = accountService.getAccoutTypeByCode(code);
		return type == null ? fallback : type.getInterestRate();
	}

	/* ------------------------------------------------------------------ math */

	public static BigDecimal monthlyPayment(BigDecimal principal, double annualRate, int months) {
		if (months <= 0) return principal;
		if (annualRate <= 0) return principal.divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
		MathContext mc = MathContext.DECIMAL64;
		BigDecimal r = BigDecimal.valueOf(annualRate).divide(BigDecimal.valueOf(1200), mc);
		BigDecimal factor = BigDecimal.ONE.add(r).pow(months, mc);
		BigDecimal payment = principal.multiply(r, mc).multiply(factor, mc).divide(factor.subtract(BigDecimal.ONE), mc);
		return payment.setScale(2, RoundingMode.HALF_UP);
	}

	public static List<ScheduleRow> schedule(BigDecimal principal, double annualRate, int months, BigDecimal payment) {
		List<ScheduleRow> rows = new ArrayList<>();
		BigDecimal r = BigDecimal.valueOf(annualRate).divide(BigDecimal.valueOf(1200), MathContext.DECIMAL64);
		BigDecimal balance = principal.setScale(2, RoundingMode.HALF_UP);
		for (int m = 1; m <= months && balance.signum() > 0; m++) {
			BigDecimal interest = balance.multiply(r).setScale(2, RoundingMode.HALF_UP);
			BigDecimal principalPart = payment.subtract(interest);
			if (m == months || principalPart.compareTo(balance) > 0) principalPart = balance;
			balance = balance.subtract(principalPart);
			rows.add(new ScheduleRow(m, principalPart.add(interest), principalPart, interest, balance));
		}
		return rows;
	}

	public static class ScheduleRow {
		private final int number;
		private final BigDecimal payment, principal, interest, balance;
		ScheduleRow(int number, BigDecimal payment, BigDecimal principal, BigDecimal interest, BigDecimal balance) {
			this.number = number; this.payment = payment; this.principal = principal; this.interest = interest; this.balance = balance;
		}
		public int getNumber() { return number; }
		public BigDecimal getPayment() { return payment; }
		public BigDecimal getPrincipal() { return principal; }
		public BigDecimal getInterest() { return interest; }
		public BigDecimal getBalance() { return balance; }
	}

	/* ------------------------------------------------------------------ applications */

	/** Validates the form, returning field -> message for every problem (empty when valid). */
	public Map<String, String> validate(Users user, LoanApplicationForm form) {
		Map<String, String> errors = new LinkedHashMap<>();
		LoanProduct product = getProduct(form.getLoanType());
		if (product == null) {
			errors.put("loanType", "Choose a loan product.");
			return errors;
		}
		BigDecimal amount = parseMoney(form.getAmount());
		if (amount == null) errors.put("amount", "Enter a loan amount, e.g. 15000 (at most 2 decimal places).");
		else if (amount.compareTo(product.getMinAmount()) < 0 || amount.compareTo(product.getMaxAmount()) > 0)
			errors.put("amount", product.getName() + " amounts must be between " + money(product.getMinAmount()) + " and " + money(product.getMaxAmount()) + ".");

		Integer term = parseInt(form.getTermMonths());
		if (term == null || term < product.getMinTerm() || term > product.getMaxTerm())
			errors.put("termMonths", product.getName() + " terms must be between " + product.getMinTerm() + " and " + product.getMaxTerm() + " months.");

		String purpose = form.getPurpose() == null ? "" : form.getPurpose().trim();
		if (purpose.isEmpty()) errors.put("purpose", "Tell us what the loan is for.");
		else if (purpose.length() > 200) errors.put("purpose", "Purpose must be 200 characters or fewer.");

		BigDecimal income = parseMoney(form.getAnnualIncome());
		if (income == null || income.signum() <= 0 || income.compareTo(MAX_INCOME) > 0)
			errors.put("annualIncome", "Enter your gross annual income (greater than $0, at most 2 decimal places).");

		BigDecimal debts = parseMoney(form.getMonthlyDebts());
		if (debts == null || debts.compareTo(MAX_DEBTS) > 0)
			errors.put("monthlyDebts", "Enter your monthly housing and debt payments (0 or more, at most 2 decimal places).");

		if (form.getEmploymentStatus() == null || !EMPLOYMENT_STATUSES.containsKey(form.getEmploymentStatus()))
			errors.put("employmentStatus", "Select your employment status.");

		if (getOwnedChecking(user, parseLong(form.getDisbursementAccountId())) == null)
			errors.put("disbursementAccountId", "Choose one of your checking accounts to receive the funds.");
		return errors;
	}

	/** Submits, decides and (when approved) funds a new application. */
	public LoanApplication submit(Users user, LoanApplicationForm form) {
		Map<String, String> errors = validate(user, form);
		if (!errors.isEmpty()) throw new IllegalArgumentException(errors.values().iterator().next());

		LoanProduct product = getProduct(form.getLoanType());
		LoanApplication app = new LoanApplication();
		app.setUsername(user.getUsername());
		app.setLoanTypeCode(product.getCode());
		app.setAmountRequested(parseMoney(form.getAmount()).setScale(2, RoundingMode.HALF_UP));
		app.setTermMonths(parseInt(form.getTermMonths()));
		app.setPurpose(form.getPurpose().trim());
		app.setAnnualIncome(parseMoney(form.getAnnualIncome()).setScale(2, RoundingMode.HALF_UP));
		app.setMonthlyDebts(parseMoney(form.getMonthlyDebts()).setScale(2, RoundingMode.HALF_UP));
		app.setEmploymentStatus(form.getEmploymentStatus());
		app.setDisbursementAccountId(parseLong(form.getDisbursementAccountId()));
		app.setRate(product.getRate());
		app.setMonthlyPayment(monthlyPayment(app.getAmountRequested(), app.getRate(), app.getTermMonths()));
		app.setStatus(LoanApplication.STATUS_SUBMITTED);
		app.setCreatedDate(new Date());
		app = applicationRepository.save(app);
		auditService.record(AuditService.LOAN_APPLICATION, appTarget(app),
				"Submitted " + money(app.getAmountRequested()) + " over " + app.getTermMonths() + " months");

		decide(app);
		app.setDecidedDate(new Date());
		app.setDecidedBy("system");
		auditService.record(AuditService.LOAN_APPLICATION, appTarget(app),
				"Automated decision " + app.getStatus() + " (DTI " + pct(app.getDti()) + ")");

		if (LoanApplication.STATUS_APPROVED.equals(app.getStatus())) fund(app, user);
		else if (LoanApplication.STATUS_PENDING_REVIEW.equals(app.getStatus()))
			userService.addNotification(user, NotificationType.LOAN, "Your " + productName(app) + " application is being reviewed by an underwriter", "/loans");
		return applicationRepository.save(app);
	}

	/** Deterministic decision engine based on debt-to-income ratio and amount. */
	void decide(LoanApplication app) {
		BigDecimal monthlyIncome = app.getAnnualIncome().divide(BigDecimal.valueOf(12), 6, RoundingMode.HALF_UP);
		BigDecimal dti = app.getMonthlyDebts().add(app.getMonthlyPayment())
				.multiply(BigDecimal.valueOf(100)).divide(monthlyIncome, 2, RoundingMode.HALF_UP);
		app.setDti(dti.doubleValue());

		if (dti.doubleValue() > DTI_REVIEW_MAX) {
			app.setStatus(LoanApplication.STATUS_DECLINED);
			app.setDecisionReason("Your debt-to-income ratio would be " + pct(app.getDti())
					+ ", above our maximum of " + pct(DTI_REVIEW_MAX) + ". A smaller amount or longer term may help.");
		} else if (dti.doubleValue() > DTI_APPROVE_MAX) {
			app.setStatus(LoanApplication.STATUS_PENDING_REVIEW);
			app.setDecisionReason("Your debt-to-income ratio of " + pct(app.getDti()) + " is between "
					+ pct(DTI_APPROVE_MAX) + " and " + pct(DTI_REVIEW_MAX) + ", so an underwriter will review your application.");
		} else if (app.getAmountRequested().compareTo(REVIEW_AMOUNT) > 0) {
			app.setStatus(LoanApplication.STATUS_PENDING_REVIEW);
			app.setDecisionReason("Loans above " + money(REVIEW_AMOUNT) + " are reviewed by an underwriter. Your debt-to-income ratio is "
					+ pct(app.getDti()) + ".");
		} else {
			app.setStatus(LoanApplication.STATUS_APPROVED);
			app.setDecisionReason("Approved: your debt-to-income ratio of " + pct(app.getDti())
					+ " is within our " + pct(DTI_APPROVE_MAX) + " guideline.");
		}
	}

	/** Creates the loan account and disburses the principal into the chosen checking account. */
	private void fund(LoanApplication app, Users applicant) {
		Account checking = getOwnedChecking(applicant, app.getDisbursementAccountId());
		if (checking == null)
			throw new IllegalStateException("The disbursement checking account no longer belongs to the applicant.");
		AccountType type = accountService.getAccoutTypeByCode(app.getLoanTypeCode());
		if (type == null) throw new IllegalStateException("Loan product " + app.getLoanTypeCode() + " is not configured.");

		Calendar due = Calendar.getInstance();
		due.add(Calendar.MONTH, 1);
		Long maxNum = accountRepository.findMaxAccountNumber();

		Account loan = new Account();
		loan.setAccountNumber(maxNum == null ? 1000001L : maxNum + 1);
		loan.setName(type.getName());
		loan.setAccountType(type);
		loan.setOwnershipType(accountService.getOwnershipTypeIndividual());
		loan.setAccountStanding(standingRepository.findByCode(Constants.ACCT_STND_OPEN_CODE));
		loan.setOwner(applicant);
		loan.setOpeningBalance(app.getAmountRequested());
		loan.setCurrentBalance(BigDecimal.ZERO.setScale(2));
		loan.setInterestRate(app.getRate());
		loan.setPaymentAmount(app.getMonthlyPayment().doubleValue());
		loan.setPaymentTerm(app.getTermMonths());
		loan.setPaymentDue(due.getTime());
		loan.setDateOpened(new Date());
		loan.setAccountTransactionList(new ArrayList<>());
		loan = accountRepository.save(loan);

		postLoanLedger(loan.getId(), app.getAmountRequested(), Constants.ACCT_TRAN_TYPE_EFT_CODE,
				"Loan principal advanced to checking " + mask(checking.getAccountNumber()));

		AccountTransaction disbursement = new AccountTransaction();
		disbursement.setAmount(app.getAmountRequested());
		disbursement.setDescription("Loan disbursement - " + type.getName() + " " + mask(loan.getAccountNumber()));
		disbursement.setTransactionType(accountService.getTransactionTypeByCode(Constants.ACCT_TRAN_TYPE_DEPOSIT_CODE));
		disbursement.setTransactionCategory(accountService.getTransactionCategoryByCode(Constants.ACCT_TRAN_CAT_MISC_CODE));
		accountService.creditTransaction(checking, disbursement);

		app.setLoanAccountId(loan.getId());
		app.setStatus(LoanApplication.STATUS_FUNDED);
		auditService.record(AuditService.LOAN_APPLICATION, appTarget(app),
				"Funded " + money(app.getAmountRequested()) + " to checking " + mask(checking.getAccountNumber()));
		userService.addNotification(applicant, NotificationType.LOAN, "Your " + type.getName() + " of " + money(app.getAmountRequested())
				+ " was approved and deposited to " + checking.getName(), "/loans");
	}

	public List<LoanApplication> getApplications(Users user) {
		return applicationRepository.findByUsernameOrderByCreatedDateDesc(user.getUsername());
	}

	public LoanApplication getOwnedApplication(Users user, Long id) {
		if (id == null) return null;
		LoanApplication app = applicationRepository.findById(id).orElse(null);
		return app != null && Objects.equals(app.getUsername(), user.getUsername()) ? app : null;
	}

	/* ------------------------------------------------------------------ admin */

	public List<LoanApplication> getPendingReview() {
		return applicationRepository.findByStatusOrderByCreatedDateAsc(LoanApplication.STATUS_PENDING_REVIEW);
	}

	public List<LoanApplication> getRecentDecisions() {
		return applicationRepository.findTop25ByStatusInOrderByDecidedDateDesc(Arrays.asList(
				LoanApplication.STATUS_FUNDED, LoanApplication.STATUS_APPROVED, LoanApplication.STATUS_DECLINED));
	}

	public Map<String, String> applicantNames(List<LoanApplication> apps) {
		Map<String, String> names = new LinkedHashMap<>();
		for (LoanApplication a : apps) {
			names.computeIfAbsent(a.getUsername(), u -> {
				Users user = userService.findByUsername(u);
				UserProfile p = user == null ? null : user.getUserProfile();
				return p == null ? u : (p.getFirstName() + " " + p.getLastName()).trim();
			});
		}
		return names;
	}

	public LoanApplication adminApprove(Long id, String note, String admin) {
		LoanApplication app = requirePending(id);
		Users applicant = userService.findByUsername(app.getUsername());
		if (applicant == null) throw new IllegalStateException("The applicant no longer exists.");
		app.setStatus(LoanApplication.STATUS_APPROVED);
		app.setDecisionReason("Approved by underwriter" + noteSuffix(note));
		app.setDecidedBy(admin);
		app.setDecidedDate(new Date());
		auditService.record(AuditService.LOAN_APPLICATION, appTarget(app), "Approved by " + admin + noteSuffix(note));
		fund(app, applicant);
		return applicationRepository.save(app);
	}

	public LoanApplication adminDecline(Long id, String note, String admin) {
		LoanApplication app = requirePending(id);
		app.setStatus(LoanApplication.STATUS_DECLINED);
		app.setDecisionReason("Declined after underwriter review" + noteSuffix(note));
		app.setDecidedBy(admin);
		app.setDecidedDate(new Date());
		auditService.record(AuditService.LOAN_APPLICATION, appTarget(app), "Declined by " + admin + noteSuffix(note));
		Users applicant = userService.findByUsername(app.getUsername());
		if (applicant != null)
			userService.addNotification(applicant, NotificationType.LOAN, "Your " + productName(app) + " application was declined after review", "/loans");
		return applicationRepository.save(app);
	}

	private LoanApplication requirePending(Long id) {
		LoanApplication app = id == null ? null : applicationRepository.findById(id).orElse(null);
		if (app == null) throw new IllegalArgumentException("Application not found.");
		if (!LoanApplication.STATUS_PENDING_REVIEW.equals(app.getStatus()))
			throw new IllegalStateException("Application #" + id + " is not awaiting review.");
		return app;
	}

	/* ------------------------------------------------------------------ loan accounts */

	public List<Account> getLoanAccounts(Users user) {
		return accountService.getAllAccounts(user).stream()
				.filter(a -> a.getAccountType() != null && LOAN_CATEGORY.equals(a.getAccountType().getCategory()))
				.sorted(Comparator.comparing(Account::getDateOpened, Comparator.nullsLast(Comparator.reverseOrder())))
				.collect(Collectors.toList());
	}

	public Account getOwnedLoan(Users user, Long accountId) {
		Account a = accountId == null ? null : accountService.getAccountById(accountId);
		if (a == null || a.getAccountType() == null || !LOAN_CATEGORY.equals(a.getAccountType().getCategory())) return null;
		return isOwner(a, user) ? a : null;
	}

	public static BigDecimal monthlyDue(Account loan) {
		BigDecimal scheduled = BigDecimal.valueOf(loan.getPaymentAmount()).setScale(2, RoundingMode.HALF_UP);
		return scheduled.min(loan.getCurrentBalance());
	}

	public static int percentPaid(Account loan) {
		BigDecimal opening = loan.getOpeningBalance();
		if (opening == null || opening.signum() <= 0) return 0;
		BigDecimal paid = opening.subtract(loan.getCurrentBalance());
		return paid.multiply(BigDecimal.valueOf(100)).divide(opening, 0, RoundingMode.DOWN).max(BigDecimal.ZERO).min(BigDecimal.valueOf(100)).intValue();
	}

	/** Pays a loan from one of the user's checking accounts. Returns a confirmation message. */
	public String makePayment(Users user, Long loanId, Long fromId, String amountText, String preset) {
		Account loan = getOwnedLoan(user, loanId);
		if (loan == null) throw new IllegalArgumentException("Loan not found.");
		BigDecimal outstanding = loan.getCurrentBalance();
		if (outstanding.signum() <= 0) throw new IllegalStateException("This loan is already paid off.");
		Account from = getOwnedChecking(user, fromId);
		if (from == null) throw new IllegalArgumentException("Choose one of your checking accounts to pay from.");

		BigDecimal amount;
		if ("monthly".equals(preset)) amount = monthlyDue(loan);
		else if ("payoff".equals(preset)) amount = outstanding;
		else {
			amount = parseMoney(amountText);
			if (amount == null) throw new IllegalArgumentException("Enter a valid payment amount with at most 2 decimal places.");
		}
		if (amount.compareTo(new BigDecimal("0.01")) < 0)
			throw new IllegalArgumentException("Payment amount must be at least $0.01.");
		if (amount.compareTo(outstanding) > 0)
			throw new IllegalArgumentException("Payment of " + money(amount) + " is more than the outstanding balance of " + money(outstanding) + ".");
		if (amount.compareTo(from.getCurrentBalance()) > 0)
			throw new IllegalArgumentException("Insufficient funds: " + from.getName() + " has " + money(from.getCurrentBalance()) + " available.");

		AccountTransaction debit = new AccountTransaction();
		debit.setAmount(amount);
		debit.setDescription("Loan payment - " + loan.getName() + " " + mask(loan.getAccountNumber()));
		debit.setTransactionType(accountService.getTransactionTypeByCode(Constants.ACCT_TRAN_TYPE_PAYMENT_CODE));
		accountService.debitTransaction(from, debit);

		postLoanLedger(loan.getId(), amount.negate(), Constants.ACCT_TRAN_TYPE_PAYMENT_CODE,
				"Payment received from checking " + mask(from.getAccountNumber()));

		loan = accountService.getAccountById(loan.getId());
		BigDecimal remaining = loan.getCurrentBalance();
		boolean paidOff = remaining.signum() <= 0;
		if (paidOff) {
			loan.setAccountStanding(standingRepository.findByCode(STANDING_PAID));
			loan.setPaymentDue(null);
			loan.setDateClosed(new Date());
		} else if (amount.compareTo(BigDecimal.valueOf(loan.getPaymentAmount()).setScale(2, RoundingMode.HALF_UP)) >= 0
				&& loan.getPaymentDue() != null) {
			Calendar due = Calendar.getInstance();
			due.setTime(loan.getPaymentDue());
			due.add(Calendar.MONTH, 1);
			loan.setPaymentDue(due.getTime());
		}
		accountRepository.save(loan);

		auditService.record(AuditService.LOAN_PAYMENT, loan.getName() + " " + mask(loan.getAccountNumber()),
				"Paid " + money(amount) + " from checking " + mask(from.getAccountNumber()) + "; remaining " + money(remaining)
						+ (paidOff ? " (paid off)" : ""));
		if (paidOff) {
			userService.addNotification(user, NotificationType.LOAN, "Congratulations! Your " + loan.getName() + " is paid off", "/loans");
			return "Payment of " + money(amount) + " received. Congratulations - your " + loan.getName() + " is paid off!";
		}
		return "Payment of " + money(amount) + " received. Remaining balance: " + money(remaining) + ".";
	}

	/* Writes a ledger entry directly on the loan account so no overdraft logic is applied. */
	private void postLoanLedger(Long loanAccountId, BigDecimal signedAmount, String typeCode, String description) {
		Account loan = accountService.getAccountById(loanAccountId);
		Long next = transactionRepository.findMaxTransactionNumber();
		BigDecimal balance = loan.getCurrentBalance().add(signedAmount);
		loan.setCurrentBalance(balance);

		AccountTransaction t = new AccountTransaction();
		t.setTransactionNumber(next == null ? 5000001L : next + 1);
		t.setAmount(signedAmount);
		t.setRunningBalance(balance);
		t.setDescription(description);
		t.setTransactionDate(new Date());
		t.setTransactionType(accountService.getTransactionTypeByCode(typeCode));
		t.setTransactionCategory(accountService.getTransactionCategoryByCode(Constants.ACCT_TRAN_CAT_MISC_CODE));
		t.setTransactionState(accountService.getTransactionState().stream()
				.filter(s -> Constants.ACCT_TRAN_ST_COMP_CODE.equals(s.getCode())).findFirst().orElse(null));
		t.setAccount(loan);
		transactionRepository.save(t);
		if (loan.getAccountTransactionList() != null) loan.getAccountTransactionList().add(t);
		accountRepository.save(loan);
	}

	@Override
	public void deleteUserData(Users user) {
		applicationRepository.deleteByUsername(user.getUsername());
	}

	/* ------------------------------------------------------------------ helpers */

	public Account getOwnedChecking(Users user, Long accountId) {
		if (accountId == null) return null;
		return accountService.getCheckingAccounts(user).stream()
				.filter(a -> a.getId().equals(accountId)).findFirst().orElse(null);
	}

	private static boolean isOwner(Account a, Users u) {
		return (a.getOwner() != null && Objects.equals(a.getOwner().getId(), u.getId()))
				|| (a.getCoowner() != null && Objects.equals(a.getCoowner().getId(), u.getId()));
	}

	private String productName(LoanApplication app) {
		LoanProduct p = getProduct(app.getLoanTypeCode());
		return p == null ? "loan" : p.getName();
	}

	private String appTarget(LoanApplication app) {
		return "Application #" + app.getId() + " (" + productName(app) + ")";
	}

	private static String noteSuffix(String note) {
		if (note == null || note.isBlank()) return "";
		String n = note.trim();
		return ": " + (n.length() > 300 ? n.substring(0, 300) : n);
	}

	static BigDecimal parseMoney(String text) {
		if (text == null) return null;
		String t = text.trim().replace("$", "").replace(",", "");
		if (t.isEmpty()) return null;
		try {
			BigDecimal v = new BigDecimal(t);
			if (v.signum() < 0 || v.stripTrailingZeros().scale() > 2) return null;
			return v;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static Integer parseInt(String text) {
		try { return text == null ? null : Integer.valueOf(text.trim()); } catch (NumberFormatException e) { return null; }
	}

	private static Long parseLong(String text) {
		try { return text == null ? null : Long.valueOf(text.trim()); } catch (NumberFormatException e) { return null; }
	}

	public static String money(BigDecimal v) {
		return v == null ? "$0.00" : NumberFormat.getCurrencyInstance(Locale.US).format(v);
	}

	private static String pct(double v) {
		return String.format(Locale.US, "%.1f%%", v);
	}

	public static String mask(Long accountNumber) {
		String s = String.valueOf(accountNumber);
		return "\u2022\u2022" + (s.length() <= 4 ? s : s.substring(s.length() - 4));
	}
}
