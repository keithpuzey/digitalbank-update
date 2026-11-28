package io.digisic.bank.controller.web;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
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

import io.digisic.bank.model.SavingsGoal;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.AccountService;
import io.digisic.bank.service.SavingsGoalService;
import io.digisic.bank.service.SavingsGoalService.ContributionResult;
import io.digisic.bank.service.SavingsGoalService.GoalView;
import io.digisic.bank.service.UserService;
import io.digisic.bank.util.MoneyInput;

@Controller
@RequestMapping("/goals")
public class WebSavingsGoalController extends WebCommonController {

	private static final String VIEW_GOALS = "goals";
	private static final String REDIRECT_GOALS = "redirect:/goals";

	@Autowired
	private SavingsGoalService goalService;

	@Autowired
	private AccountService accountService;

	@Autowired
	private UserService userService;

	@GetMapping
	public String goals(Principal principal, Model model) {
		setDisplayDefaults(principal, model);
		Users user = userService.findByUsername(principal.getName());
		populate(user, model);
		return VIEW_GOALS;
	}

	@PostMapping
	public String create(Principal principal, Model model, RedirectAttributes redirectAttrs,
						 @RequestParam(required = false) String name,
						 @RequestParam(required = false) String icon,
						 @RequestParam(required = false) String targetAmount,
						 @RequestParam(required = false) String targetDate,
						 @RequestParam(required = false) String savingsAccountId) {
		Users user = userService.findByUsername(principal.getName());
		try {
			SavingsGoal goal = goalService.createGoal(user, name, icon, targetAmount, targetDate, parseId(savingsAccountId));
			redirectAttrs.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Your goal \"" + goal.getName() + "\" has been created.");
			return REDIRECT_GOALS;
		} catch (IllegalArgumentException e) {
			setDisplayDefaults(principal, model);
			model.addAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
			model.addAttribute("showCreateForm", true);
			model.addAttribute("formName", name);
			model.addAttribute("formIcon", icon);
			model.addAttribute("formTargetAmount", targetAmount);
			model.addAttribute("formTargetDate", targetDate);
			model.addAttribute("formSavingsAccountId", savingsAccountId);
			populate(user, model);
			return VIEW_GOALS;
		}
	}

	@PostMapping("/{id}/contribute")
	public String contribute(Principal principal, RedirectAttributes redirectAttrs,
							 @PathVariable("id") String id,
							 @RequestParam(required = false) String checkingAccountId,
							 @RequestParam(required = false) String amount) {
		Users user = userService.findByUsername(principal.getName());
		try {
			ContributionResult result = goalService.contribute(user, parseId(id), parseId(checkingAccountId), amount);
			SavingsGoal goal = result.getGoal();
			if (result.isJustCompleted()) {
				redirectAttrs.addFlashAttribute("celebrate", true);
				redirectAttrs.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Congratulations! You reached your \""
						+ goal.getName() + "\" goal of $" + fmt(goal.getTargetAmount()) + ".");
			} else {
				redirectAttrs.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "$" + fmt(MoneyInput.parse(amount, "Amount", SavingsGoalService.MAX_TARGET))
						+ " added to \"" + goal.getName() + "\".");
			}
			redirectAttrs.addFlashAttribute("highlightGoalId", goal.getId());
		} catch (IllegalArgumentException e) {
			redirectAttrs.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
		}
		return REDIRECT_GOALS;
	}

	@PostMapping("/{id}/withdraw")
	public String withdraw(Principal principal, RedirectAttributes redirectAttrs,
						   @PathVariable("id") String id,
						   @RequestParam(required = false) String checkingAccountId,
						   @RequestParam(required = false) String amount) {
		Users user = userService.findByUsername(principal.getName());
		try {
			SavingsGoal goal = goalService.withdraw(user, parseId(id), parseId(checkingAccountId), amount);
			redirectAttrs.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "$" + fmt(MoneyInput.parse(amount, "Amount", SavingsGoalService.MAX_TARGET))
					+ " moved from \"" + goal.getName() + "\" back to checking.");
			redirectAttrs.addFlashAttribute("highlightGoalId", goal.getId());
		} catch (IllegalArgumentException e) {
			redirectAttrs.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
		}
		return REDIRECT_GOALS;
	}

	@PostMapping("/{id}/delete")
	public String delete(Principal principal, RedirectAttributes redirectAttrs, @PathVariable("id") String id) {
		Users user = userService.findByUsername(principal.getName());
		try {
			SavingsGoal goal = goalService.deleteGoal(user, parseId(id));
			redirectAttrs.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, "Goal \"" + goal.getName()
					+ "\" deleted. Any money saved remains in your savings account.");
		} catch (IllegalArgumentException e) {
			redirectAttrs.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
		}
		return REDIRECT_GOALS;
	}

	private void populate(Users user, Model model) {
		List<GoalView> goals = goalService.getGoalViews(user);
		BigDecimal totalSaved = BigDecimal.ZERO;
		long active = 0, completed = 0;
		for (GoalView g : goals) {
			totalSaved = totalSaved.add(g.getGoal().getSavedAmount());
			if (g.getGoal().isCompleted()) completed++; else active++;
		}
		model.addAttribute("goals", goals);
		model.addAttribute("totalSaved", totalSaved);
		model.addAttribute("activeCount", active);
		model.addAttribute("completedCount", completed);
		model.addAttribute("savingsAccounts", accountService.getSavingsAccounts(user));
		model.addAttribute("checkingAccounts", accountService.getCheckingAccounts(user));
		model.addAttribute("goalIcons", SavingsGoalService.ICONS);
		model.addAttribute("minTargetDate", LocalDate.now().plusDays(1).toString());
	}

	private static Long parseId(String raw) {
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
