package io.digisic.bank.controller.web;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import io.digisic.bank.model.P2PPayment;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.P2PPaymentService;
import io.digisic.bank.service.P2PPaymentService.P2PValidationException;
import io.digisic.bank.service.P2PPaymentService.PaymentDraft;
import io.digisic.bank.service.UserService;
import jakarta.servlet.http.HttpSession;

@Controller
@RequestMapping("/payments")
public class WebP2PController extends WebCommonController {

	private static final String VIEW_SEND = "p2p/send";
	private static final String VIEW_REVIEW = "p2p/review";
	private static final String VIEW_SUCCESS = "p2p/success";
	private static final String VIEW_HISTORY = "p2p/history";
	private static final String SESSION_PENDING = "p2pPendingPayment";

	@Autowired
	private P2PPaymentService paymentService;

	@Autowired
	private UserService userService;

	/** Payment details held in the session between the review and confirm steps. */
	static class PendingPayment implements java.io.Serializable {
		private static final long serialVersionUID = 1L;
		final String token = UUID.randomUUID().toString();
		final Long fromAccountId;
		final String recipient;
		final String amount;
		final String memo;

		PendingPayment(Long fromAccountId, String recipient, String amount, String memo) {
			this.fromAccountId = fromAccountId;
			this.recipient = recipient;
			this.amount = amount;
			this.memo = memo;
		}
	}

	@GetMapping("/send")
	public String sendForm(Principal principal, Model model, HttpSession session,
			@RequestParam(name = "edit", required = false) boolean edit) {

		setDisplayDefaults(principal, model);
		Users user = userService.findByUsername(principal.getName());

		PendingPayment pending = (PendingPayment) session.getAttribute(SESSION_PENDING);
		session.removeAttribute(SESSION_PENDING);
		if (edit && pending != null) {
			populateForm(model, user, pending.fromAccountId, pending.recipient, pending.amount, pending.memo);
		} else {
			populateForm(model, user, null, "", "", "");
		}
		return VIEW_SEND;
	}

	@PostMapping("/send")
	public String review(Principal principal, Model model, HttpSession session,
			@RequestParam(name = "fromAccountId", required = false) Long fromAccountId,
			@RequestParam(name = "recipient", required = false, defaultValue = "") String recipient,
			@RequestParam(name = "amount", required = false, defaultValue = "") String amount,
			@RequestParam(name = "memo", required = false, defaultValue = "") String memo) {

		setDisplayDefaults(principal, model);
		Users user = userService.findByUsername(principal.getName());

		try {
			PaymentDraft draft = paymentService.validate(user, fromAccountId, recipient, amount, memo);
			PendingPayment pending = new PendingPayment(fromAccountId, recipient.trim(),
					draft.getAmount().toPlainString(), draft.getMemo() == null ? "" : draft.getMemo());
			session.setAttribute(SESSION_PENDING, pending);
			model.addAttribute("draft", draft);
			model.addAttribute("recipientInput", recipient.trim());
			model.addAttribute("fromAccountLabel", draft.getFromAccount().getName() + " (..."
					+ lastFour(draft.getFromAccount().getAccountNumber()) + ")");
			model.addAttribute("token", pending.token);
			return VIEW_REVIEW;
		} catch (P2PValidationException e) {
			model.addAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
			populateForm(model, user, fromAccountId, recipient, amount, memo);
			return VIEW_SEND;
		}
	}

	@PostMapping("/send/confirm")
	public String confirm(Principal principal, Model model, HttpSession session,
			@RequestParam(name = "token", required = false) String token) {

		Users user = userService.findByUsername(principal.getName());
		PendingPayment pending = (PendingPayment) session.getAttribute(SESSION_PENDING);

		if (pending == null || token == null || !pending.token.equals(token)) {
			setDisplayDefaults(principal, model);
			model.addAttribute(MODEL_ATT_ERROR_MSG,
					"This payment has expired or was already submitted. Please check your payment history before trying again.");
			populateForm(model, user, null, "", "", "");
			return VIEW_SEND;
		}
		session.removeAttribute(SESSION_PENDING);

		try {
			P2PPayment payment = paymentService.send(user, pending.fromAccountId, pending.recipient, pending.amount,
					pending.memo);
			return "redirect:/payments/send/success?ref=" + payment.getReference();
		} catch (P2PValidationException e) {
			setDisplayDefaults(principal, model);
			model.addAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
			populateForm(model, user, pending.fromAccountId, pending.recipient, pending.amount, pending.memo);
			return VIEW_SEND;
		}
	}

	@GetMapping("/send/success")
	public String success(Principal principal, Model model, @RequestParam(name = "ref", required = false) String ref) {

		Users user = userService.findByUsername(principal.getName());
		P2PPayment payment = paymentService.getPaymentForUser(user, ref);
		if (payment == null || !user.getUsername().equals(payment.getSenderUsername())) {
			return "redirect:/payments/history";
		}
		setDisplayDefaults(principal, model);
		model.addAttribute("payment", payment);
		model.addAttribute("fromAccountName", accountName(user, payment.getFromAccountId()));
		return VIEW_SUCCESS;
	}

	@GetMapping("/history")
	public String history(Principal principal, Model model,
			@RequestParam(name = "filter", required = false, defaultValue = "all") String filter) {

		setDisplayDefaults(principal, model);
		Users user = userService.findByUsername(principal.getName());
		String username = user.getUsername();

		String f = filter.toLowerCase(Locale.ROOT);
		if (!f.equals("sent") && !f.equals("received")) f = "all";

		Date monthStart = Date.from(LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
		BigDecimal sentMonth = BigDecimal.ZERO.setScale(2);
		BigDecimal receivedMonth = BigDecimal.ZERO.setScale(2);
		int sentCount = 0;
		int receivedCount = 0;

		List<P2PPayment> all = paymentService.getHistory(user);
		List<P2PPayment> rows = new ArrayList<>();
		for (P2PPayment p : all) {
			boolean sent = username.equals(p.getSenderUsername());
			if (sent) sentCount++; else receivedCount++;
			if (!p.getCreatedAt().before(monthStart)) {
				if (sent) sentMonth = sentMonth.add(p.getAmount());
				else receivedMonth = receivedMonth.add(p.getAmount());
			}
			if (f.equals("all") || (f.equals("sent") && sent) || (f.equals("received") && !sent)) {
				rows.add(p);
			}
		}

		model.addAttribute("filter", f);
		model.addAttribute("payments", rows);
		model.addAttribute("username", username);
		model.addAttribute("sentThisMonth", sentMonth);
		model.addAttribute("receivedThisMonth", receivedMonth);
		model.addAttribute("paymentCount", all.size());
		model.addAttribute("sentCount", sentCount);
		model.addAttribute("receivedCount", receivedCount);
		return VIEW_HISTORY;
	}

	private void populateForm(Model model, Users user, Long fromAccountId, String recipient, String amount,
			String memo) {
		var accounts = paymentService.getFundingAccounts(user);
		if (fromAccountId == null && !accounts.isEmpty()) fromAccountId = accounts.get(0).getId();
		model.addAttribute(MODEL_ATT_ACCT_LIST, accounts);
		model.addAttribute("fromAccountId", fromAccountId);
		model.addAttribute("recipient", recipient);
		model.addAttribute("amount", amount);
		model.addAttribute("memo", memo);
		model.addAttribute("maxPerPayment", P2PPaymentService.MAX_PER_PAYMENT);
		model.addAttribute("maxPerDay", P2PPaymentService.MAX_PER_DAY);
		model.addAttribute("remainingToday", paymentService.getRemainingDailyLimit(user));
		model.addAttribute("maxMemo", P2PPaymentService.MAX_MEMO_LENGTH);
	}

	private String accountName(Users user, Long accountId) {
		return paymentService.getFundingAccounts(user).stream().filter(a -> a.getId().equals(accountId))
				.map(a -> a.getName() + " (..." + lastFour(a.getAccountNumber()) + ")").findFirst().orElse("Your account");
	}

	static String lastFour(Long accountNumber) {
		String s = String.valueOf(accountNumber);
		return s.length() <= 4 ? s : s.substring(s.length() - 4);
	}
}
