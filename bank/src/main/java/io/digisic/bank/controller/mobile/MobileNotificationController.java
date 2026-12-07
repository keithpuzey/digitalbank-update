package io.digisic.bank.controller.mobile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.digisic.bank.controller.CommonController;
import io.digisic.bank.exception.RestObjectNotFoundException;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.Notification;
import io.digisic.bank.model.TransactionDispute;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.DisputeService;
import io.digisic.bank.service.NotificationService;

/* Notifications (header bell on the web) and transaction disputes. */
@RestController
public class MobileNotificationController extends CommonController {

	@Autowired private NotificationService notificationService;
	@Autowired private DisputeService disputeService;

	@GetMapping("/api/v1/notifications")
	public ResponseEntity<?> notifications(@RequestParam(defaultValue = "false") boolean unread) {
		List<Map<String, Object>> list = new ArrayList<>();
		for (Notification n : notificationService.all(getAuthenticatedUser())) {
			if (!unread || !n.isRead()) list.add(ApiViews.notification(n));
		}
		return ResponseEntity.ok(list);
	}

	@GetMapping("/api/v1/notifications/count")
	public ResponseEntity<?> count() {
		return ResponseEntity.ok(ApiViews.map("unread", notificationService.unreadCount(getAuthenticatedUser())));
	}

	@PostMapping("/api/v1/notifications/{id}/read")
	public ResponseEntity<?> read(@PathVariable Long id, @RequestParam(defaultValue = "true") boolean read) {
		if (!notificationService.setRead(getAuthenticatedUser(), id, read)) throw new RestObjectNotFoundException("Notification not found.");
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/api/v1/notifications/read-all")
	public ResponseEntity<?> readAll() {
		return ResponseEntity.ok(ApiViews.map("updated", notificationService.markAllRead(getAuthenticatedUser())));
	}

	@DeleteMapping("/api/v1/notifications/{id}")
	public ResponseEntity<?> delete(@PathVariable Long id) {
		if (!notificationService.delete(getAuthenticatedUser(), id)) throw new RestObjectNotFoundException("Notification not found.");
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/api/v1/disputes")
	public ResponseEntity<?> disputes() {
		List<Map<String, Object>> list = new ArrayList<>();
		for (TransactionDispute d : disputeService.getDisputes(getAuthenticatedUser())) list.add(dispute(d));
		return ResponseEntity.ok(list);
	}

	@GetMapping("/api/v1/disputes/eligible")
	public ResponseEntity<?> eligible() {
		List<Map<String, Object>> list = new ArrayList<>();
		for (AccountTransaction t : disputeService.getDisputableTransactions(getAuthenticatedUser())) list.add(ApiViews.transaction(t));
		return ResponseEntity.ok(list);
	}

	@GetMapping("/api/v1/disputes/reasons")
	public ResponseEntity<?> reasons() {
		Map<String, String> reasons = new LinkedHashMap<>();
		for (TransactionDispute.Reason r : TransactionDispute.Reason.values()) reasons.put(r.name(), r.getLabel());
		return ResponseEntity.ok(reasons);
	}

	@PostMapping("/api/v1/disputes")
	public ResponseEntity<?> file(@RequestBody DisputeRequest body) {
		Users user = getAuthenticatedUser();
		DisputeRequest b = body == null ? new DisputeRequest(null, null, null) : body;
		return ResponseEntity.status(HttpStatus.CREATED).body(dispute(disputeService.fileDispute(user, b.transactionId(), b.reason(), b.details())));
	}

	@PostMapping("/api/v1/disputes/{id}/withdraw")
	public ResponseEntity<?> withdraw(@PathVariable Long id) {
		return ResponseEntity.ok(dispute(disputeService.withdraw(getAuthenticatedUser(), id)));
	}

	private static Map<String, Object> dispute(TransactionDispute d) {
		return ApiViews.map(
				"id", d.getId(),
				"transactionId", d.getTransactionId(),
				"transactionNumber", d.getTransactionNumber(),
				"transactionDescription", d.getTransactionDescription(),
				"transactionDate", d.getTransactionDate(),
				"accountId", d.getAccountId(),
				"accountName", d.getAccountName(),
				"amount", ApiViews.money(d.getAmount()),
				"reason", d.getReason().name(),
				"reasonLabel", d.getReason().getLabel(),
				"details", d.getDetails(),
				"status", d.getStatus().name(),
				"statusLabel", d.isOpen() ? "Under review" : d.getStatus().getLabel(),
				"resolutionNote", d.getResolutionNote(),
				"refundTransactionNumber", d.getRefundTransactionNumber(),
				"createdDate", d.getCreatedDate(),
				"resolvedDate", d.getResolvedDate());
	}

	record DisputeRequest(Long transactionId, String reason, String details) {}
}
