package io.digisic.bank.controller.mobile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.digisic.bank.controller.CommonController;
import io.digisic.bank.exception.RestObjectNotFoundException;
import io.digisic.bank.model.Account;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.AuditService;
import io.digisic.bank.service.StatementService;
import io.digisic.bank.service.StatementService.Line;
import io.digisic.bank.service.StatementService.Statement;

/* Account statements as JSON or CSV (CSV cells are protected against spreadsheet formula injection). */
@RestController
public class MobileStatementController extends CommonController {

	@Autowired private StatementService statementService;
	@Autowired private AuditService auditService;

	@GetMapping("/api/v1/statements/months")
	public ResponseEntity<?> months() {
		List<String> list = new ArrayList<>();
		for (YearMonth m : StatementService.recentMonths()) list.add(m.toString());
		return ResponseEntity.ok(list);
	}

	@GetMapping("/api/v1/account/{id}/statement")
	public ResponseEntity<?> statement(@PathVariable Long id,
									   @RequestParam(required = false) String month,
									   @RequestParam(required = false) String from,
									   @RequestParam(required = false) String to,
									   @RequestParam(required = false) String format,
									   @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String accept) {
		Users user = getAuthenticatedUser();
		Account account = statementService.findOwnedAccount(user, id);
		if (account == null) throw new RestObjectNotFoundException("Account not found.");
		LocalDate[] period = StatementService.resolvePeriod(month, from, to);
		Statement s = statementService.build(account, period[0], period[1]);

		boolean csv = "csv".equalsIgnoreCase(format) || (accept != null && accept.contains("text/csv"));
		if (csv) {
			auditService.record(AuditService.STATEMENT_EXPORT, s.getMaskedAccountNumber(), "CSV via API " + s.getFromText() + " to " + s.getToText());
			return ResponseEntity.ok()
					.contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
					.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(s.getCsvFilename()).build().toString())
					.body(statementService.toCsv(s));
		}

		List<Map<String, Object>> lines = new ArrayList<>();
		for (Line l : s.getLines()) {
			lines.add(ApiViews.map("date", l.getDate(), "transactionNumber", l.getTransactionNumber(), "description", l.getDescription(),
					"type", l.getType(), "category", l.getCategory(), "amount", ApiViews.money(l.getAmount()), "balance", ApiViews.money(l.getBalance())));
		}
		return ResponseEntity.ok(ApiViews.map(
				"accountId", account.getId(),
				"accountName", account.getName(),
				"maskedAccountNumber", s.getMaskedAccountNumber(),
				"from", s.getFromText(),
				"to", s.getToText(),
				"periodLabel", s.getPeriodLabel(),
				"openingBalance", ApiViews.money(s.getOpeningBalance()),
				"totalCredits", ApiViews.money(s.getTotalCredits()),
				"totalDebits", ApiViews.money(s.getTotalDebits()),
				"closingBalance", ApiViews.money(s.getClosingBalance()),
				"creditCount", s.getCreditCount(),
				"debitCount", s.getDebitCount(),
				"transactions", lines));
	}
}
