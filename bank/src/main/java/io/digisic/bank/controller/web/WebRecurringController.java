package io.digisic.bank.controller.web;

import java.security.Principal;
import java.time.LocalDate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import io.digisic.bank.service.RecurringChargeService;
import io.digisic.bank.service.UserService;

@Controller
@RequestMapping("/recurring")
public class WebRecurringController extends WebCommonController {

	@Autowired private RecurringChargeService recurringService;
	@Autowired private UserService userService;

	@GetMapping
	public String recurring(Principal principal, Model model) {
		setDisplayDefaults(principal, model);
		model.addAttribute("summary", recurringService.getSummary(userService.findByUsername(principal.getName())));
		model.addAttribute("today", LocalDate.now());
		model.addAttribute("lookbackMonths", RecurringChargeService.LOOKBACK_MONTHS);
		return "recurring";
	}
}
