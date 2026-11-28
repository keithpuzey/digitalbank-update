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

import io.digisic.bank.model.LoanApplication;
import io.digisic.bank.model.LoanProduct;
import io.digisic.bank.service.LoanService;

/* Underwriter queue for loan applications that need manual review. /admin/** requires ROLE_ADMIN. */
@Controller
@RequestMapping("/admin/loans")
public class WebAdminLoanController extends WebCommonController {

	@Autowired private LoanService loanService;

	@GetMapping
	public String queue(Principal principal, Model model) {
		setDisplayDefaults(principal, model);
		List<LoanApplication> pending = loanService.getPendingReview();
		List<LoanApplication> decided = loanService.getRecentDecisions();
		List<LoanApplication> all = new ArrayList<>(pending);
		all.addAll(decided);
		java.util.Map<String, String> productNames = new java.util.HashMap<>();
		for (LoanProduct p : loanService.getProducts()) productNames.put(p.getCode(), p.getName());
		model.addAttribute("pending", pending);
		model.addAttribute("decisions", decided);
		model.addAttribute("applicantNames", loanService.applicantNames(all));
		model.addAttribute("productNames", productNames);
		return "admin-loans";
	}

	@PostMapping("/{id}/approve")
	public String approve(Principal principal, @PathVariable Long id, @RequestParam(required = false) String note, RedirectAttributes ra) {
		try {
			LoanApplication app = loanService.adminApprove(id, note, principal.getName());
			ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Application #" + app.getId() + " approved and "
					+ LoanService.money(app.getAmountRequested()) + " disbursed to the applicant.");
		} catch (IllegalArgumentException | IllegalStateException e) {
			ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
		}
		return "redirect:/admin/loans";
	}

	@PostMapping("/{id}/decline")
	public String decline(Principal principal, @PathVariable Long id, @RequestParam(required = false) String note, RedirectAttributes ra) {
		try {
			LoanApplication app = loanService.adminDecline(id, note, principal.getName());
			ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Application #" + app.getId() + " declined.");
		} catch (IllegalArgumentException | IllegalStateException e) {
			ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
		}
		return "redirect:/admin/loans";
	}
}
