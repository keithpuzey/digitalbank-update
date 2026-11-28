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

import io.digisic.bank.model.DebitCard;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.CardService;
import io.digisic.bank.service.UserService;

@Controller
@RequestMapping("/cards")
public class WebCardController extends WebCommonController {

	private static final String REDIRECT_CARDS = "redirect:/cards";

	@Autowired
	private CardService cardService;

	@Autowired
	private UserService userService;

	@GetMapping
	public String cards(Principal principal, Model model) {
		setDisplayDefaults(principal, model);
		Users user = userService.findByUsername(principal.getName());
		cardService.issueMissingCards(user);
		model.addAttribute("cards", cardService.getCards(user));
		model.addAttribute("accountsById", cardService.checkingAccounts(user));
		model.addAttribute("maxSpendLimit", CardService.MAX_SPEND_LIMIT);
		model.addAttribute("maxAtmLimit", CardService.MAX_ATM_LIMIT);
		return "cards";
	}

	@PostMapping("/{id}/freeze")
	public String freeze(Principal principal, @PathVariable Long id, RedirectAttributes ra) {
		return run(id, ra, () -> {
			DebitCard c = cardService.freeze(user(principal), id);
			return "Card " + c.getMaskedNumber() + " is frozen. New purchases and withdrawals will be declined.";
		});
	}

	@PostMapping("/{id}/unfreeze")
	public String unfreeze(Principal principal, @PathVariable Long id, RedirectAttributes ra) {
		return run(id, ra, () -> {
			DebitCard c = cardService.unfreeze(user(principal), id);
			return "Card " + c.getMaskedNumber() + " is active again.";
		});
	}

	@PostMapping("/{id}/controls")
	public String controls(Principal principal, @PathVariable Long id, RedirectAttributes ra,
						   @RequestParam(defaultValue = "false") boolean onlinePurchases,
						   @RequestParam(defaultValue = "false") boolean internationalUse,
						   @RequestParam(defaultValue = "false") boolean atmWithdrawals,
						   @RequestParam(defaultValue = "false") boolean contactless) {
		return run(id, ra, () -> {
			String changes = cardService.updateControls(user(principal), id, onlinePurchases, internationalUse, atmWithdrawals, contactless);
			return changes.isEmpty() ? "No changes to card controls." : "Card controls updated: " + changes + ".";
		});
	}

	@PostMapping("/{id}/limits")
	public String limits(Principal principal, @PathVariable Long id, RedirectAttributes ra,
						 @RequestParam(required = false) String dailySpendLimit,
						 @RequestParam(required = false) String dailyAtmLimit) {
		return run(id, ra, () -> {
			String changes = cardService.updateLimits(user(principal), id, dailySpendLimit, dailyAtmLimit);
			return changes.isEmpty() ? "No changes to card limits." : "Card limits updated: " + changes + ".";
		});
	}

	@PostMapping("/{id}/replace")
	public String replace(Principal principal, @PathVariable Long id, RedirectAttributes ra) {
		return run(id, ra, () -> {
			DebitCard c = cardService.replace(user(principal), id);
			ra.addAttribute("focus", c.getId());
			return "Your old card has been blocked. A replacement card " + c.getMaskedNumber()
					+ " has been issued with the same controls and limits.";
		});
	}

	private interface CardAction { String apply(); }

	private String run(Long id, RedirectAttributes ra, CardAction action) {
		try {
			ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, action.apply());
			if (!ra.asMap().containsKey("focus")) ra.addAttribute("focus", id);
		} catch (IllegalArgumentException | IllegalStateException e) {
			ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
		}
		return REDIRECT_CARDS;
	}

	private Users user(Principal principal) {
		return userService.findByUsername(principal.getName());
	}
}
