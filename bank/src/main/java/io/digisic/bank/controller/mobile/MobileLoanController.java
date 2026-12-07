package io.digisic.bank.controller.mobile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import io.digisic.bank.controller.CommonController;
import io.digisic.bank.exception.RestObjectNotFoundException;
import io.digisic.bank.model.Account;
import io.digisic.bank.model.LoanApplication;
import io.digisic.bank.model.LoanApplicationForm;
import io.digisic.bank.model.LoanProduct;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.IdempotencyService;
import io.digisic.bank.service.LoanService;
import io.digisic.bank.service.LoanService.ScheduleRow;

/* Loans: products, quotes, applications (instant DTI decision), loan accounts and payments. */
@RestController
public class MobileLoanController extends CommonController {

	@Autowired private LoanService loanService;
	@Autowired private IdempotencyService idempotency;

	@GetMapping("/api/v1/loans/products")
	public ResponseEntity<?> products() {
		List<Map<String, Object>> list = new ArrayList<>();
		for (LoanProduct p : loanService.getProducts()) {
			list.add(ApiViews.map("code", p.getCode(), "name", p.getName(), "tagline", p.getTagline(), "rate", p.getRate(),
					"minAmount", p.getMinAmount(), "maxAmount", p.getMaxAmount(), "minTerm", p.getMinTerm(), "maxTerm", p.getMaxTerm(),
					"defaultAmount", p.getDefaultAmount(), "defaultTerm", p.getDefaultTerm()));
		}
		return ResponseEntity.ok(ApiViews.map("products", list, "employmentStatuses", LoanService.EMPLOYMENT_STATUSES));
	}

	/* Monthly payment and amortization schedule; nothing is saved. */
	@PostMapping("/api/v1/loans/quote")
	public ResponseEntity<?> quote(@RequestBody QuoteRequest body) {
		QuoteRequest b = body == null ? new QuoteRequest(null, null, null) : body;
		LoanProduct p = loanService.getProduct(b.productCode());
		if (p == null) throw new IllegalArgumentException("Choose a loan product (PLN, AUT or MRG).");
		if (b.amount() == null || b.amount().compareTo(p.getMinAmount()) < 0 || b.amount().compareTo(p.getMaxAmount()) > 0
				|| b.amount().stripTrailingZeros().scale() > 2) {
			throw new IllegalArgumentException(p.getName() + " amounts must be between " + LoanService.money(p.getMinAmount())
					+ " and " + LoanService.money(p.getMaxAmount()) + ".");
		}
		if (b.termMonths() == null || b.termMonths() < p.getMinTerm() || b.termMonths() > p.getMaxTerm()) {
			throw new IllegalArgumentException(p.getName() + " terms must be between " + p.getMinTerm() + " and " + p.getMaxTerm() + " months.");
		}
		BigDecimal payment = LoanService.monthlyPayment(b.amount(), p.getRate(), b.termMonths());
		List<Map<String, Object>> rows = new ArrayList<>();
		BigDecimal totalPaid = BigDecimal.ZERO;
		for (ScheduleRow r : LoanService.schedule(b.amount(), p.getRate(), b.termMonths(), payment)) {
			totalPaid = totalPaid.add(r.getPayment());
			rows.add(ApiViews.map("month", r.getNumber(), "payment", r.getPayment(), "principal", r.getPrincipal(),
					"interest", r.getInterest(), "balance", r.getBalance()));
		}
		return ResponseEntity.ok(ApiViews.map("productCode", p.getCode(), "rate", p.getRate(), "amount", ApiViews.money(b.amount()),
				"termMonths", b.termMonths(), "monthlyPayment", payment, "totalPaid", ApiViews.money(totalPaid),
				"totalInterest", ApiViews.money(totalPaid.subtract(b.amount())), "schedule", rows));
	}

	@PostMapping("/api/v1/loans/applications")
	public ResponseEntity<?> apply(@RequestBody ApplicationRequest body) {
		ApplicationRequest b = body == null ? new ApplicationRequest(null, null, null, null, null, null, null, null) : body;
		LoanApplicationForm form = new LoanApplicationForm();
		form.setLoanType(b.productCode());
		form.setAmount(ApiViews.text(b.amount()));
		form.setTermMonths(b.termMonths() == null ? null : String.valueOf(b.termMonths()));
		form.setPurpose(b.purpose());
		form.setAnnualIncome(ApiViews.text(b.annualIncome()));
		form.setMonthlyDebts(ApiViews.text(b.monthlyDebts()));
		form.setEmploymentStatus(b.employmentStatus());
		form.setDisbursementAccountId(b.depositAccountId() == null ? null : String.valueOf(b.depositAccountId()));
		LoanApplication app = loanService.submit(getAuthenticatedUser(), form);
		return ResponseEntity.status(HttpStatus.CREATED).body(view(app));
	}

	@GetMapping("/api/v1/loans/applications")
	public ResponseEntity<?> applications() {
		List<Map<String, Object>> list = new ArrayList<>();
		for (LoanApplication a : loanService.getApplications(getAuthenticatedUser())) list.add(view(a));
		return ResponseEntity.ok(list);
	}

	@GetMapping("/api/v1/loans/applications/{id}")
	public ResponseEntity<?> application(@PathVariable Long id) {
		LoanApplication a = loanService.getOwnedApplication(getAuthenticatedUser(), id);
		if (a == null) throw new RestObjectNotFoundException("Application not found.");
		return ResponseEntity.ok(view(a));
	}

	@GetMapping("/api/v1/loans")
	public ResponseEntity<?> loans() {
		List<Map<String, Object>> list = new ArrayList<>();
		for (Account a : loanService.getLoanAccounts(getAuthenticatedUser())) list.add(loan(a));
		return ResponseEntity.ok(list);
	}

	/* Body: fromAccountId plus either amount or preset MONTHLY / PAYOFF. */
	@PostMapping("/api/v1/loans/{id}/payments")
	public ResponseEntity<?> pay(@PathVariable Long id, @RequestBody PaymentRequest body,
								 @RequestHeader(value = IdempotencyService.HEADER, required = false) String key) {
		Users user = getAuthenticatedUser();
		PaymentRequest b = body == null ? new PaymentRequest(null, null, null) : body;
		String preset = b.preset() == null ? null : b.preset().trim().toLowerCase(java.util.Locale.ROOT);
		return idempotency.execute(user.getUsername(), key, () -> {
			String message = loanService.makePayment(user, id, b.fromAccountId(), ApiViews.text(b.amount()), preset);
			Account loan = loanService.getOwnedLoan(user, id);
			return ResponseEntity.ok(ApiViews.map("message", message, "loan", loan == null ? null : loan(loan)));
		});
	}

	private Map<String, Object> view(LoanApplication a) {
		LoanProduct p = loanService.getProduct(a.getLoanTypeCode());
		return ApiViews.map(
				"id", a.getId(),
				"productCode", a.getLoanTypeCode(),
				"productName", p == null ? a.getLoanTypeCode() : p.getName(),
				"amount", ApiViews.money(a.getAmountRequested()),
				"termMonths", a.getTermMonths(),
				"rate", a.getRate(),
				"monthlyPayment", ApiViews.money(a.getMonthlyPayment()),
				"status", a.getStatus(),
				"statusLabel", a.getStatusLabel(),
				"dti", a.getDti(),
				"decisionReason", a.getDecisionReason(),
				"createdDate", a.getCreatedDate(),
				"decidedDate", a.getDecidedDate(),
				"loanAccountId", a.getLoanAccountId());
	}

	private static Map<String, Object> loan(Account a) {
		return ApiViews.map(
				"id", a.getId(),
				"name", a.getName(),
				"accountNumber", a.getAccountNumber(),
				"type", a.getAccountType() == null ? null : a.getAccountType().getName(),
				"balance", ApiViews.money(a.getCurrentBalance()),
				"originalAmount", ApiViews.money(a.getOpeningBalance()),
				"rate", a.getInterestRate(),
				"monthlyDue", LoanService.monthlyDue(a),
				"percentPaid", LoanService.percentPaid(a),
				"dateOpened", a.getDateOpened());
	}

	record QuoteRequest(String productCode, BigDecimal amount, Integer termMonths) {}

	record ApplicationRequest(String productCode, BigDecimal amount, Integer termMonths, BigDecimal annualIncome,
							  BigDecimal monthlyDebts, String employmentStatus, Long depositAccountId, String purpose) {}

	record PaymentRequest(Long fromAccountId, BigDecimal amount, String preset) {}
}
