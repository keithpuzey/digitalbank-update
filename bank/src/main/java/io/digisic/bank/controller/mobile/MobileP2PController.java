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
import io.digisic.bank.model.P2PPayment;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.IdempotencyService;
import io.digisic.bank.service.P2PPaymentService;
import io.digisic.bank.service.P2PPaymentService.PaymentDraft;

/* Send Money to another Digital Bank customer (same rules and limits as the web). */
@RestController
public class MobileP2PController extends CommonController {

	@Autowired private P2PPaymentService p2pService;
	@Autowired private IdempotencyService idempotency;

	@GetMapping("/api/v1/p2p/limits")
	public ResponseEntity<?> limits() {
		Users user = getAuthenticatedUser();
		List<Map<String, Object>> accounts = new ArrayList<>();
		for (Account a : p2pService.getFundingAccounts(user)) accounts.add(ApiViews.account(a));
		return ResponseEntity.ok(ApiViews.map(
				"perPayment", P2PPaymentService.MAX_PER_PAYMENT,
				"dailyLimit", P2PPaymentService.MAX_PER_DAY,
				"remainingToday", p2pService.getRemainingDailyLimit(user),
				"fundingAccounts", accounts));
	}

	/* Review step: validates everything without moving money. */
	@PostMapping("/api/v1/p2p/preview")
	public ResponseEntity<?> preview(@RequestBody SendRequest body) {
		Users user = getAuthenticatedUser();
		SendRequest b = body == null ? new SendRequest(null, null, null, null) : body;
		PaymentDraft d = p2pService.validate(user, b.fromAccountId(), b.recipient(), ApiViews.text(b.amount()), b.memo());
		return ResponseEntity.ok(ApiViews.map(
				"fromAccount", ApiViews.account(d.getFromAccount()),
				"recipientName", d.getRecipientDisplay(),
				"amount", ApiViews.money(d.getAmount()),
				"memo", d.getMemo(),
				"remainingTodayAfter", ApiViews.money(p2pService.getRemainingDailyLimit(user).subtract(d.getAmount()).max(BigDecimal.ZERO))));
	}

	@PostMapping("/api/v1/p2p")
	public ResponseEntity<?> send(@RequestBody SendRequest body,
								  @RequestHeader(value = IdempotencyService.HEADER, required = false) String key) {
		Users user = getAuthenticatedUser();
		SendRequest b = body == null ? new SendRequest(null, null, null, null) : body;
		return idempotency.execute(user.getUsername(), key, () -> {
			P2PPayment p = p2pService.send(user, b.fromAccountId(), b.recipient(), ApiViews.text(b.amount()), b.memo());
			return ResponseEntity.status(HttpStatus.CREATED).body(view(p, user));
		});
	}

	@GetMapping("/api/v1/p2p")
	public ResponseEntity<?> history() {
		Users user = getAuthenticatedUser();
		List<Map<String, Object>> list = new ArrayList<>();
		for (P2PPayment p : p2pService.getHistory(user)) list.add(view(p, user));
		return ResponseEntity.ok(list);
	}

	@GetMapping("/api/v1/p2p/{reference}")
	public ResponseEntity<?> payment(@PathVariable String reference) {
		Users user = getAuthenticatedUser();
		P2PPayment p = p2pService.getPaymentForUser(user, reference);
		if (p == null) throw new RestObjectNotFoundException("Payment not found.");
		return ResponseEntity.ok(view(p, user));
	}

	private static Map<String, Object> view(P2PPayment p, Users user) {
		boolean sent = user.getUsername().equals(p.getSenderUsername());
		return ApiViews.map(
				"reference", p.getReference(),
				"direction", sent ? "SENT" : "RECEIVED",
				"counterpartyName", sent ? p.getRecipientDisplay() : p.getSenderDisplay(),
				"amount", ApiViews.money(p.getAmount()),
				"memo", p.getMemo(),
				"accountId", sent ? p.getFromAccountId() : p.getToAccountId(),
				"createdDate", p.getCreatedAt(),
				"status", p.getStatus());
	}

	record SendRequest(Long fromAccountId, String recipient, BigDecimal amount, String memo) {}
}
