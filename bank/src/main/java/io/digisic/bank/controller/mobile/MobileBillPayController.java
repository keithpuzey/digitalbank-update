package io.digisic.bank.controller.mobile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import io.digisic.bank.controller.CommonController;
import io.digisic.bank.model.BillPayment;
import io.digisic.bank.model.Payee;
import io.digisic.bank.model.ScheduledPayment;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.BillPayService;
import io.digisic.bank.service.BillPayService.ScheduleView;
import io.digisic.bank.service.IdempotencyService;

/* Bill Pay: payees, one-time and recurring payments, history. */
@RestController
public class MobileBillPayController extends CommonController {

	@Autowired private BillPayService billPayService;
	@Autowired private IdempotencyService idempotency;

	@GetMapping("/api/v1/billpay/payees")
	public ResponseEntity<?> payees() {
		List<Map<String, Object>> list = new ArrayList<>();
		for (Payee p : billPayService.getPayees(getAuthenticatedUser())) list.add(payee(p));
		return ResponseEntity.ok(list);
	}

	@PostMapping("/api/v1/billpay/payees")
	public ResponseEntity<?> addPayee(@RequestBody PayeeRequest body) {
		PayeeRequest b = body == null ? new PayeeRequest(null, null, null) : body;
		Payee p = billPayService.addPayee(getAuthenticatedUser(), b.name(), b.accountReference(),
				b.categoryCode() == null ? "BIL" : b.categoryCode());
		return ResponseEntity.status(HttpStatus.CREATED).body(payee(p));
	}

	@DeleteMapping("/api/v1/billpay/payees/{id}")
	public ResponseEntity<?> deletePayee(@PathVariable Long id) {
		billPayService.deletePayee(getAuthenticatedUser(), id);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/api/v1/billpay/payments")
	public ResponseEntity<?> payments() {
		List<Map<String, Object>> list = new ArrayList<>();
		for (ScheduleView v : billPayService.getSchedules(getAuthenticatedUser())) list.add(schedule(v));
		return ResponseEntity.ok(list);
	}

	/* A payment dated today is attempted immediately: check status / lastResult in the response. */
	@PostMapping("/api/v1/billpay/payments")
	public ResponseEntity<?> schedulePayment(@RequestBody PaymentRequest body,
											 @RequestHeader(value = IdempotencyService.HEADER, required = false) String key) {
		Users user = getAuthenticatedUser();
		PaymentRequest b = body == null ? new PaymentRequest(null, null, null, null, null, null) : body;
		return idempotency.execute(user.getUsername(), key, () -> {
			ScheduledPayment s = billPayService.schedulePayment(user, b.payeeId(), b.fromAccountId(), ApiViews.text(b.amount()),
					b.paymentDate(), b.frequency() == null ? "ONCE" : b.frequency(), b.memo());
			ScheduleView view = billPayService.getSchedules(user).stream()
					.filter(v -> v.getPayment().getId().equals(s.getId())).findFirst().orElse(null);
			return ResponseEntity.status(HttpStatus.CREATED).body(view == null ? ApiViews.map("id", s.getId()) : schedule(view));
		});
	}

	@PostMapping("/api/v1/billpay/payments/{id}/cancel")
	public ResponseEntity<?> cancel(@PathVariable Long id) {
		Users user = getAuthenticatedUser();
		billPayService.cancel(user, id);
		return ResponseEntity.ok(billPayService.getSchedules(user).stream()
				.filter(v -> v.getPayment().getId().equals(id)).findFirst().map(MobileBillPayController::schedule).orElse(null));
	}

	@GetMapping("/api/v1/billpay/history")
	public ResponseEntity<?> history() {
		List<Map<String, Object>> list = new ArrayList<>();
		for (BillPayment p : billPayService.getHistory(getAuthenticatedUser())) {
			list.add(ApiViews.map("id", p.getId(), "payeeName", p.getPayeeName(), "amount", ApiViews.money(p.getAmount()),
					"paymentDate", p.getPaymentDate(), "status", p.getStatus().name(), "message", p.getMessage(),
					"transactionNumber", p.getTransactionNumber()));
		}
		return ResponseEntity.ok(list);
	}

	@GetMapping("/api/v1/billpay/summary")
	public ResponseEntity<?> summary() {
		BillPayService.Summary s = billPayService.getSummary(getAuthenticatedUser());
		return ResponseEntity.ok(ApiViews.map("activeCount", s.getActiveCount(),
				"dueNext30Days", ApiViews.money(s.getDueNext30Days()), "paidThisMonth", ApiViews.money(s.getPaidThisMonth())));
	}

	private static Map<String, Object> payee(Payee p) {
		return ApiViews.map("id", p.getId(), "name", p.getName(), "accountReference", p.getAccountReference(),
				"maskedReference", p.getMaskedReference(), "categoryCode", p.getCategoryCode());
	}

	private static Map<String, Object> schedule(ScheduleView v) {
		ScheduledPayment s = v.getPayment();
		return ApiViews.map(
				"id", s.getId(),
				"payeeId", s.getPayeeId(),
				"payeeName", v.getPayeeName(),
				"fromAccountId", s.getFromAccountId(),
				"fromAccountName", v.getAccount() == null ? null : v.getAccount().getName(),
				"amount", ApiViews.money(s.getAmount()),
				"frequency", s.getFrequency().name(),
				"frequencyLabel", s.getFrequency().getLabel(),
				"nextPaymentDate", s.getNextPaymentDate(),
				"lastPaymentDate", s.getLastPaymentDate(),
				"paymentsMade", s.getPaymentsMade(),
				"status", s.getStatus().name(),
				"lastResult", s.getLastResult(),
				"memo", s.getMemo());
	}

	record PayeeRequest(String name, String accountReference, String categoryCode) {}

	record PaymentRequest(Long payeeId, Long fromAccountId, BigDecimal amount, String paymentDate, String frequency, String memo) {}
}
