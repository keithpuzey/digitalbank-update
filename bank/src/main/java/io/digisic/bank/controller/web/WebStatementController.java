package io.digisic.bank.controller.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.AuditService;
import io.digisic.bank.service.StatementService;
import io.digisic.bank.service.StatementService.Statement;
import io.digisic.bank.service.StatementService.StatementException;
import io.digisic.bank.service.UserService;
import jakarta.servlet.http.HttpServletResponse;

@Controller
@RequestMapping("/statements")
public class WebStatementController extends WebCommonController {

	private static final String VIEW_INDEX = "statements/index";
	private static final String VIEW_STATEMENT = "statements/view";

	@Autowired
	private StatementService statementService;

	@Autowired
	private UserService userService;

	@Autowired
	private AuditService auditService;

	@GetMapping({ "", "/" })
	public String index(Principal principal, Model model,
			@RequestParam(name = "accountId", required = false) String accountId) {
		setDisplayDefaults(principal, model);
		Users user = userService.findByUsername(principal.getName());
		populateForm(model, user, accountId, "month", YearMonth.now().toString(), null, null);
		return VIEW_INDEX;
	}

	@GetMapping("/view")
	public String view(Principal principal, Model model,
			@RequestParam(name = "accountId", required = false) String accountId,
			@RequestParam(name = "period", required = false) String period,
			@RequestParam(name = "month", required = false) String month,
			@RequestParam(name = "from", required = false) String from,
			@RequestParam(name = "to", required = false) String to) {

		setDisplayDefaults(principal, model);
		Users user = userService.findByUsername(principal.getName());
		try {
			Statement statement = load(user, accountId, period, month, from, to);
			model.addAttribute("statement", statement);
			model.addAttribute("customer", user.getUserProfile());
			model.addAttribute("generatedOn", new java.util.Date());
			return VIEW_STATEMENT;
		} catch (StatementException e) {
			model.addAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
			populateForm(model, user, accountId, period, month, from, to);
			return VIEW_INDEX;
		}
	}

	@GetMapping("/csv")
	public ModelAndView csv(Principal principal, Model model, HttpServletResponse response,
			@RequestParam(name = "accountId", required = false) String accountId,
			@RequestParam(name = "period", required = false) String period,
			@RequestParam(name = "month", required = false) String month,
			@RequestParam(name = "from", required = false) String from,
			@RequestParam(name = "to", required = false) String to) throws IOException {

		Users user = userService.findByUsername(principal.getName());
		Statement statement;
		try {
			statement = load(user, accountId, period, month, from, to);
		} catch (StatementException e) {
			setDisplayDefaults(principal, model);
			model.addAttribute(MODEL_ATT_ERROR_MSG, e.getMessage());
			populateForm(model, user, accountId, period, month, from, to);
			return new ModelAndView(VIEW_INDEX);
		}

		byte[] body = statementService.toCsv(statement).getBytes(StandardCharsets.UTF_8);
		auditService.record(AuditService.STATEMENT_EXPORT, statement.getMaskedAccountNumber(),
				"period=" + statement.getFromText() + ".." + statement.getToText());

		response.setContentType("text/csv; charset=UTF-8");
		response.setHeader("Content-Disposition", "attachment; filename=\"" + statement.getCsvFilename() + "\"");
		response.setHeader("Cache-Control", "no-store");
		response.setHeader("X-Content-Type-Options", "nosniff");
		response.setContentLength(body.length);
		response.getOutputStream().write(body);
		response.flushBuffer();
		return null;
	}

	private Statement load(Users user, String accountIdText, String period, String month, String from, String to) {
		Long accountId = parseId(accountIdText);
		Account account = statementService.findOwnedAccount(user, accountId);
		if (account == null) {
			throw new StatementException("Please choose one of your accounts.");
		}
		String effectiveMonth = "custom".equalsIgnoreCase(period) ? null : month;
		LocalDate[] range = StatementService.resolvePeriod(effectiveMonth, from, to);
		return statementService.build(account, range[0], range[1]);
	}

	private void populateForm(Model model, Users user, String accountId, String period, String month, String from,
			String to) {
		Map<String, String> months = new LinkedHashMap<>();
		DateTimeFormatter label = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US);
		for (YearMonth ym : StatementService.recentMonths()) months.put(ym.toString(), ym.format(label));

		boolean custom = "custom".equalsIgnoreCase(period)
				|| ((month == null || month.isBlank()) && from != null && !from.isBlank());
		YearMonth now = YearMonth.now();

		model.addAttribute(MODEL_ATT_ACCT_LIST, statementService.getAccountsForUser(user));
		model.addAttribute("selectedAccountId", parseId(accountId));
		model.addAttribute("months", months);
		model.addAttribute("period", custom ? "custom" : "month");
		model.addAttribute("month", month == null || month.isBlank() ? now.toString() : month);
		model.addAttribute("from", from == null || from.isBlank() ? now.atDay(1).toString() : from);
		model.addAttribute("to", to == null || to.isBlank() ? LocalDate.now().toString() : to);
		model.addAttribute("maxDays", StatementService.MAX_RANGE_DAYS);
	}

	private static Long parseId(String text) {
		if (text == null || text.isBlank()) return null;
		try {
			return Long.valueOf(text.trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
