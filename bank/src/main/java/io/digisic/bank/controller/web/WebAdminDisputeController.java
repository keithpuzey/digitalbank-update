package io.digisic.bank.controller.web;

import java.security.Principal;
import java.util.ArrayList;
import java.util.List;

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
import io.digisic.bank.service.DisputeService;

/* Review queue for customer transaction disputes. /admin/** requires ROLE_ADMIN. */
@Controller
@RequestMapping("/admin/disputes")
public class WebAdminDisputeController extends WebCommonController {

	private static final String REDIRECT = "redirect:/admin/disputes";

	@Autowired private DisputeService disputeService;

	@GetMapping
	public String queue(Principal principal, Model model) {
		setDisplayDefaults(principal, model);
		List<TransactionDispute> open = disputeService.getOpenDisputes();
		List<TransactionDispute> decided = disputeService.getRecentDecisions();
		List<TransactionDispute> all = new ArrayList<>(open);
		all.addAll(decided);
		model.addAttribute("openDisputes", open);
		model.addAttribute("decisions", decided);
		model.addAttribute("customerNames", disputeService.customerNames(all));
		return "admin/disputes";
	}

	@PostMapping("/{id}/refund")
	public String refund(Principal principal, @PathVariable Long id, @RequestParam(required = false) String note, RedirectAttributes ra) {
		try {
			TransactionDispute d = disputeService.refund(id, note, principal.getName());
			ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Dispute #" + d.getId() + " approved and $"
					+ String.format("%,.2f", d.getAmount()) + " refunded to " + d.getAccountName() + ".");
		} catch (IllegalArgumentException | IllegalStateException e) {
			ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
		}
		return REDIRECT;
	}

	@PostMapping("/{id}/reject")
	public String reject(Principal principal, @PathVariable Long id, @RequestParam(required = false) String note, RedirectAttributes ra) {
		try {
			TransactionDispute d = disputeService.reject(id, note, principal.getName());
			ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Dispute #" + d.getId() + " rejected.");
		} catch (IllegalArgumentException | IllegalStateException e) {
			ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
		}
		return REDIRECT;
	}
}
