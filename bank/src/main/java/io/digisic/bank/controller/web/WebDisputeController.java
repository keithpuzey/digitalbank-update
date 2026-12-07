package io.digisic.bank.controller.web;

import java.security.Principal;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.digisic.bank.model.TransactionDispute;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.DisputeService;
import io.digisic.bank.service.UserService;

@Controller
@RequestMapping("/disputes")
public class WebDisputeController extends WebCommonController {

	private static final String VIEW = "disputes";
	private static final String REDIRECT = "redirect:/disputes";

	@Autowired private DisputeService disputeService;
	@Autowired private UserService userService;

	/* ?transactionId= preselects a transaction (used by the "Dispute" links on account pages). */
	@GetMapping
	public String disputes(Principal principal, Model model, @RequestParam(required = false) String transactionId) {
		setDisplayDefaults(principal, model);
		Users user = userService.findByUsername(principal.getName());
		populate(user, model);
		if (transactionId != null) {
			Long id = WebBillPayController.parseId(transactionId);
			boolean disputable = disputeService.getDisputableTransactions(user).stream().anyMatch(t -> t.getId().equals(id));
			if (disputable) {
				model.addAttribute("formTransactionId", transactionId);
				model.addAttribute("showDisputeForm", true);
			} else {
				model.addAttribute(MODEL_ATT_ERROR_MSG, "That transaction can't be disputed. It may already be disputed, be older than "
						+ DisputeService.DISPUTE_WINDOW_DAYS + " days, or not be a debit from your account.");
			}
		}
		return VIEW;
	}

	@PostMapping
	public String file(Principal principal, Model model, RedirectAttributes ra,
					   @RequestParam(required = false) String transactionId,
					   @RequestParam(required = false) String reason,
					   @RequestParam(required = false) String details) {
		Users user = userService.findByUsername(principal.getName());
		try {
			TransactionDispute d = disputeService.fileDispute(user, WebBillPayController.parseId(transactionId), reason, details);
			ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Dispute #" + d.getId() + " submitted for transaction "
					+ d.getTransactionNumber() + ". We'll review it and update its status here.");
			ra.addFlashAttribute("highlightDisputeId", d.getId());
			return REDIRECT;
		} catch (IllegalArgumentException e) {
			setDisplayDefaults(principal, model);
			model.addAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
			model.addAttribute("showDisputeForm", true);
			model.addAttribute("formTransactionId", transactionId);
			model.addAttribute("formReason", reason);
			model.addAttribute("formDetails", details);
			populate(user, model);
			return VIEW;
		}
	}

	@PostMapping("/{id}/withdraw")
	public String withdraw(Principal principal, RedirectAttributes ra, @PathVariable("id") String id) {
		try {
			TransactionDispute d = disputeService.withdraw(userService.findByUsername(principal.getName()), WebBillPayController.parseId(id));
			ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Dispute #" + d.getId() + " withdrawn.");
		} catch (IllegalArgumentException e) {
			ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
		}
		return REDIRECT;
	}

	private void populate(Users user, Model model) {
		model.addAttribute("disputes", disputeService.getDisputes(user));
		model.addAttribute("disputableTransactions", disputeService.getDisputableTransactions(user));
		model.addAttribute("reasons", TransactionDispute.Reason.values());
		model.addAttribute("disputeWindowDays", DisputeService.DISPUTE_WINDOW_DAYS);
	}
}
