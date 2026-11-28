package io.digisic.bank.controller.web;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.LoanApplication;
import io.digisic.bank.model.LoanApplicationForm;
import io.digisic.bank.model.LoanProduct;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.AccountService;
import io.digisic.bank.service.LoanService;
import io.digisic.bank.service.UserService;

@Controller
@RequestMapping("/loans")
public class WebLoanController extends WebCommonController {

	@Autowired private LoanService loanService;
	@Autowired private AccountService accountService;
	@Autowired private UserService userService;

	@GetMapping
	public String loans(Principal principal, Model model) {
		setDisplayDefaults(principal, model);
		Users user = user(principal);
		List<Account> loans = loanService.getLoanAccounts(user);

		BigDecimal outstanding = BigDecimal.ZERO;
		BigDecimal monthly = BigDecimal.ZERO;
		Date nextDue = null;
		Map<Long, Integer> percentPaid = new HashMap<>();
		for (Account loan : loans) {
			percentPaid.put(loan.getId(), LoanService.percentPaid(loan));
			if (loan.getCurrentBalance().signum() > 0) {
				outstanding = outstanding.add(loan.getCurrentBalance());
				monthly = monthly.add(LoanService.monthlyDue(loan));
				if (loan.getPaymentDue() != null && (nextDue == null || loan.getPaymentDue().before(nextDue)))
					nextDue = loan.getPaymentDue();
			}
		}
		model.addAttribute("loans", loans);
		model.addAttribute("percentPaid", percentPaid);
		model.addAttribute("totalOutstanding", outstanding);
		model.addAttribute("totalMonthly", monthly);
		model.addAttribute("nextDue", nextDue);
		model.addAttribute("applications", loanService.getApplications(user));
		model.addAttribute("productNames", productNames());
		return "loans";
	}

	@GetMapping("/apply")
	public String apply(Principal principal, Model model, @RequestParam(required = false) String type) {
		setDisplayDefaults(principal, model);
		LoanApplicationForm form = new LoanApplicationForm();
		LoanProduct product = loanService.getProduct(type);
		if (product == null) product = loanService.getProduct(LoanService.PERSONAL);
		form.setLoanType(product.getCode());
		form.setAmount(product.getDefaultAmount().toPlainString());
		form.setTermMonths(String.valueOf(product.getDefaultTerm()));
		form.setMonthlyDebts("0");
		return applyView(user(principal), model, form, Collections.emptyMap());
	}

	@PostMapping("/apply")
	public String apply(Principal principal, Model model, @ModelAttribute("loanForm") LoanApplicationForm form) {
		setDisplayDefaults(principal, model);
		Users user = user(principal);
		Map<String, String> errors = loanService.validate(user, form);
		if (!errors.isEmpty()) {
			model.addAttribute(MODEL_ATT_ERROR_MSG, "Please correct the highlighted fields and submit again.");
			return applyView(user, model, form, errors);
		}
		try {
			LoanApplication app = loanService.submit(user, form);
			return "redirect:/loans/applications/" + app.getId();
		} catch (IllegalArgumentException | IllegalStateException e) {
			model.addAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
			return applyView(user, model, form, Collections.emptyMap());
		}
	}

	@GetMapping("/applications/{id}")
	public String application(Principal principal, Model model, @PathVariable Long id, RedirectAttributes ra) {
		Users user = user(principal);
		LoanApplication app = loanService.getOwnedApplication(user, id);
		if (app == null) {
			ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, "Loan application not found.");
			return "redirect:/loans";
		}
		setDisplayDefaults(principal, model);
		model.addAttribute("app", app);
		model.addAttribute("product", loanService.getProduct(app.getLoanTypeCode()));
		Account disb = accountService.getAccountById(app.getDisbursementAccountId());
		model.addAttribute("disbursementAccount", disb != null && loanService.getOwnedChecking(user, disb.getId()) != null ? disb : null);
		return "loan-result";
	}

	@GetMapping("/{accountId}")
	public String loan(Principal principal, Model model, @PathVariable Long accountId, RedirectAttributes ra) {
		Users user = user(principal);
		Account loan = loanService.getOwnedLoan(user, accountId);
		if (loan == null) {
			ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, "Loan not found.");
			return "redirect:/loans";
		}
		setDisplayDefaults(principal, model);
		BigDecimal payment = BigDecimal.valueOf(loan.getPaymentAmount()).setScale(2, java.math.RoundingMode.HALF_UP);
		List<LoanService.ScheduleRow> schedule = LoanService.schedule(loan.getOpeningBalance(), loan.getInterestRate(), loan.getPaymentTerm(), payment);
		BigDecimal totalInterest = schedule.stream().map(LoanService.ScheduleRow::getInterest).reduce(BigDecimal.ZERO, BigDecimal::add);
		model.addAttribute("loan", loan);
		model.addAttribute("schedule", schedule);
		model.addAttribute("totalInterest", totalInterest);
		model.addAttribute("percentPaid", LoanService.percentPaid(loan));
		model.addAttribute("monthlyDue", LoanService.monthlyDue(loan));
		model.addAttribute("paidOff", loan.getCurrentBalance().signum() <= 0);
		model.addAttribute("checkingAccounts", accountService.getCheckingAccounts(user));
		model.addAttribute("transactions", loan.getAccountTransactionList());
		model.addAttribute("loanMask", LoanService.mask(loan.getAccountNumber()));
		return "loan-detail";
	}

	@PostMapping("/{accountId}/pay")
	public String pay(Principal principal, @PathVariable Long accountId, RedirectAttributes ra,
					  @RequestParam(required = false) Long fromAccountId,
					  @RequestParam(required = false) String amount,
					  @RequestParam(required = false) String preset) {
		Users user = user(principal);
		if (loanService.getOwnedLoan(user, accountId) == null) {
			ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, "Loan not found.");
			return "redirect:/loans";
		}
		try {
			ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, loanService.makePayment(user, accountId, fromAccountId, amount, preset));
		} catch (IllegalArgumentException | IllegalStateException e) {
			ra.addFlashAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
			ra.addFlashAttribute("paymentAmount", amount);
			ra.addFlashAttribute("paymentFromId", fromAccountId);
		}
		return "redirect:/loans/" + accountId;
	}

	private String applyView(Users user, Model model, LoanApplicationForm form, Map<String, String> errors) {
		List<Account> checking = accountService.getCheckingAccounts(user);
		if (form.getDisbursementAccountId() == null && !checking.isEmpty())
			form.setDisbursementAccountId(String.valueOf(checking.get(0).getId()));
		model.addAttribute("loanForm", form);
		model.addAttribute("fieldErrors", errors);
		model.addAttribute("products", loanService.getProducts());
		model.addAttribute("checkingAccounts", checking);
		model.addAttribute("employmentStatuses", LoanService.EMPLOYMENT_STATUSES);
		model.addAttribute("dtiApproveMax", LoanService.DTI_APPROVE_MAX);
		model.addAttribute("dtiReviewMax", LoanService.DTI_REVIEW_MAX);
		model.addAttribute("reviewAmount", LoanService.REVIEW_AMOUNT);
		return "loan-apply";
	}

	private Map<String, String> productNames() {
		Map<String, String> names = new HashMap<>();
		for (LoanProduct p : loanService.getProducts()) names.put(p.getCode(), p.getName());
		return names;
	}

	private Users user(Principal principal) {
		return userService.findByUsername(Objects.requireNonNull(principal).getName());
	}
}
