package io.digisic.bank.controller.web;

import java.security.Principal;
import java.time.YearMonth;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.BudgetService;
import io.digisic.bank.service.UserService;

@Controller
@RequestMapping("/budgets")
public class WebBudgetController extends WebCommonController {

	private static final String VIEW_BUDGETS = "budgets";

	@Autowired
	private BudgetService budgetService;

	@Autowired
	private UserService userService;

	@GetMapping
	public String budgets(Principal principal, Model model,
						  @RequestParam(required = false) String month) {
		setDisplayDefaults(principal, model);
		Users user = userService.findByUsername(principal.getName());
		YearMonth ym = budgetService.parseMonth(month);
		if (ym == null) {
			model.addAttribute(MODEL_ATT_ERROR_MSG, "Please choose a month within the last 12 months. Showing the current month.");
			ym = YearMonth.now();
		}
		populate(user, ym, model);
		return VIEW_BUDGETS;
	}

	@PostMapping
	public String save(Principal principal, Model model, RedirectAttributes redirectAttrs,
					   @RequestParam(required = false) String categoryCode,
					   @RequestParam(required = false) String monthlyLimit,
					   @RequestParam(required = false) String month) {
		Users user = userService.findByUsername(principal.getName());
		YearMonth ym = budgetService.parseMonth(month);
		if (ym == null) ym = YearMonth.now();
		try {
			boolean created = budgetService.saveBudget(user, categoryCode, monthlyLimit);
			redirectAttrs.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, created ? "Budget created." : "Budget updated.");
			redirectAttrs.addAttribute("month", ym.toString());
			return "redirect:/budgets";
		} catch (IllegalArgumentException e) {
			setDisplayDefaults(principal, model);
			model.addAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
			model.addAttribute("formCategoryCode", categoryCode);
			model.addAttribute("formMonthlyLimit", monthlyLimit);
			populate(user, ym, model);
			return VIEW_BUDGETS;
		}
	}

	@PostMapping("/{id}/delete")
	public String delete(Principal principal, RedirectAttributes redirectAttrs,
						 @PathVariable("id") String id,
						 @RequestParam(required = false) String month) {
		Users user = userService.findByUsername(principal.getName());
		YearMonth ym = budgetService.parseMonth(month);
		try {
			Long budgetId = null;
			try { budgetId = Long.valueOf(id); } catch (NumberFormatException ignored) { }
			String name = budgetService.deleteBudget(user, budgetId);
			redirectAttrs.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Budget for " + name + " deleted.");
		} catch (IllegalArgumentException e) {
			redirectAttrs.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
		}
		redirectAttrs.addAttribute("month", (ym == null ? YearMonth.now() : ym).toString());
		return "redirect:/budgets";
	}

	private void populate(Users user, YearMonth month, Model model) {
		model.addAttribute("insights", budgetService.getInsights(user, month));
		model.addAttribute("monthOptions", budgetService.selectableMonthOptions());
		model.addAttribute("selectedMonth", month.toString());
		model.addAttribute("categories", budgetService.getBudgetableCategories());
	}
}
