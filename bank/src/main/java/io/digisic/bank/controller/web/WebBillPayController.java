package io.digisic.bank.controller.web;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.digisic.bank.model.Payee;
import io.digisic.bank.model.ScheduledPayment;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.AccountService;
import io.digisic.bank.service.BillPayService;
import io.digisic.bank.service.BudgetService;
import io.digisic.bank.service.UserService;
import io.digisic.bank.util.Constants;

@Controller
@RequestMapping("/billpay")
public class WebBillPayController extends WebCommonController {

	private static final String VIEW = "billpay";
	private static final String REDIRECT = "redirect:/billpay";

	@Autowired private BillPayService billPayService;
	@Autowired private BudgetService budgetService;
	@Autowired private AccountService accountService;
	@Autowired private UserService userService;
	@Autowired private io.digisic.bank.feature.FeatureFlagService featureFlags;

	@GetMapping
	public String billPay(Principal principal, Model model) {
		setDisplayDefaults(principal, model);
		populate(userService.findByUsername(principal.getName()), model);
		return VIEW;
	}

	@PostMapping("/payees")
	public String addPayee(Principal principal, Model model, RedirectAttributes ra,
						   @RequestParam(required = false) String name,
						   @RequestParam(required = false) String accountReference,
						   @RequestParam(required = false) String categoryCode) {
		Users user = userService.findByUsername(principal.getName());
		try {
			Payee payee = billPayService.addPayee(user, name, accountReference, categoryCode);
			ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Payee \"" + payee.getName() + "\" added.");
			return REDIRECT;
		} catch (IllegalArgumentException e) {
			setDisplayDefaults(principal, model);
			model.addAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
			model.addAttribute("showPayeeForm", true);
			model.addAttribute("formPayeeName", name);
			model.addAttribute("formPayeeReference", accountReference);
			model.addAttribute("formPayeeCategory", categoryCode);
			populate(user, model);
			return VIEW;
		}
	}

	@PostMapping("/payees/{id}/delete")
	public String deletePayee(Principal principal, RedirectAttributes ra, @PathVariable("id") String id) {
		try {
			Payee payee = billPayService.deletePayee(userService.findByUsername(principal.getName()), parseId(id));
			ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Payee \"" + payee.getName() + "\" deleted.");
		} catch (IllegalArgumentException e) {
			ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
		}
		return REDIRECT;
	}

	@PostMapping("/payments")
	public String schedule(Principal principal, Model model, RedirectAttributes ra,
						   @RequestParam(required = false) String payeeId,
						   @RequestParam(required = false) String fromAccountId,
						   @RequestParam(required = false) String amount,
						   @RequestParam(required = false) String paymentDate,
						   @RequestParam(required = false) String frequency,
						   @RequestParam(required = false) String memo) {
		Users user = userService.findByUsername(principal.getName());
		try {
			ScheduledPayment s = billPayService.schedulePayment(user, parseId(payeeId), parseId(fromAccountId),
					amount, paymentDate, frequency, memo);
			if (s.getStatus() == ScheduledPayment.Status.FAILED || (s.getPaymentsMade() == 0 && s.getLastResult() != null)) {
				ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, "Payment could not be made. " + s.getLastResult() + ".");
			} else if (s.getPaymentsMade() > 0) {
				ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Payment of $" + fmt(s.getAmount()) + " sent"
						+ (s.isActive() ? ". Next payment on " + s.getNextPaymentDate() + "." : "."));
			} else {
				ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Payment of $" + fmt(s.getAmount()) + " scheduled for "
						+ s.getNextPaymentDate() + " (" + s.getFrequency().getLabel().toLowerCase() + ").");
			}
			ra.addFlashAttribute("highlightScheduleId", s.getId());
			return REDIRECT;
		} catch (IllegalArgumentException e) {
			setDisplayDefaults(principal, model);
			model.addAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
			model.addAttribute("formPayeeId", payeeId);
			model.addAttribute("formFromAccountId", fromAccountId);
			model.addAttribute("formAmount", amount);
			model.addAttribute("formPaymentDate", paymentDate);
			model.addAttribute("formFrequency", frequency);
			model.addAttribute("formMemo", memo);
			populate(user, model);
			return VIEW;
		}
	}

	@PostMapping("/payments/{id}/cancel")
	public String cancel(Principal principal, RedirectAttributes ra, @PathVariable("id") String id) {
		try {
			billPayService.cancel(userService.findByUsername(principal.getName()), parseId(id));
			ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Scheduled payment cancelled.");
		} catch (IllegalArgumentException e) {
			ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
		}
		return REDIRECT;
	}

	private void populate(Users user, Model model) {
		model.addAttribute("payees", billPayService.getPayees(user));
		model.addAttribute("schedules", billPayService.getSchedules(user));
		model.addAttribute("history", billPayService.getHistory(user));
		model.addAttribute("summary", billPayService.getSummary(user));
		model.addAttribute("checkingAccounts", accountService.getCheckingAccounts(user));
		model.addAttribute("categories", budgetService.getBudgetableCategories());
		model.addAttribute("defaultCategory", Constants.ACCT_TRAN_CAT_BIL_CODE);
		model.addAttribute("frequencies", featureFlags.isEnabled(user.getUsername(), "recurring-payments")
				? ScheduledPayment.Frequency.values() : new ScheduledPayment.Frequency[] { ScheduledPayment.Frequency.ONCE });
		model.addAttribute("today", LocalDate.now().toString());
		model.addAttribute("maxPaymentDate", LocalDate.now().plusDays(BillPayService.MAX_DAYS_AHEAD).toString());
	}

	static Long parseId(String raw) {
		if (raw == null || raw.isBlank()) return null;
		try {
			return Long.valueOf(raw.trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static String fmt(BigDecimal v) {
		return String.format("%,.2f", v);
	}
}
