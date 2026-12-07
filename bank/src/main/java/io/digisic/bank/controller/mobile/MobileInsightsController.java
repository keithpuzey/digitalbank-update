package io.digisic.bank.controller.mobile;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.digisic.bank.controller.CommonController;
import io.digisic.bank.model.TransactionCategory;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.BudgetService;
import io.digisic.bank.service.BudgetService.BudgetLine;
import io.digisic.bank.service.BudgetService.Insights;
import io.digisic.bank.service.BudgetService.NamedAmount;
import io.digisic.bank.service.RecurringChargeService;
import io.digisic.bank.service.RecurringChargeService.RecurringCharge;

/* Budgets & spending insights and recurring-charge detection. */
@RestController
public class MobileInsightsController extends CommonController {

	private static final DateTimeFormatter MONTH_SHORT = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US);

	@Autowired private BudgetService budgetService;
	@Autowired private RecurringChargeService recurringService;

	/* month = YYYY-MM within the last 12 months; defaults to the current month. */
	@GetMapping("/api/v1/insights")
	public ResponseEntity<?> insights(@RequestParam(required = false) String month) {
		YearMonth ym = budgetService.parseMonth(month);
		if (ym == null) {
			throw new IllegalArgumentException("month must be YYYY-MM within the last " + BudgetService.MONTHS_SELECTABLE + " months.");
		}
		Insights in = budgetService.getInsights(getAuthenticatedUser(), ym);

		List<Map<String, Object>> budgets = new ArrayList<>();
		for (BudgetLine b : in.getBudgets()) {
			budgets.add(ApiViews.map(
					"id", b.getBudget().getId(),
					"categoryCode", b.getBudget().getCategoryCode(),
					"categoryName", b.getCategoryName(),
					"limit", ApiViews.money(b.getLimit()),
					"spent", ApiViews.money(b.getSpent()),
					"remaining", ApiViews.money(b.getRemaining()),
					"overBy", ApiViews.money(b.getOverBy()),
					"percent", b.getPercent(),
					"status", b.isOver() ? "OVER" : (b.getPercent() >= 80 ? "WARNING" : "OK")));
		}
		List<Map<String, Object>> byCategory = new ArrayList<>();
		for (NamedAmount n : in.getSpendingByCategory()) {
			byCategory.add(ApiViews.map("code", n.getCode(), "name", n.getName(), "amount", n.getAmount(), "count", n.getCount()));
		}
		List<Map<String, Object>> merchants = new ArrayList<>();
		for (NamedAmount n : in.getTopDescriptions()) {
			merchants.add(ApiViews.map("name", n.getName(), "amount", n.getAmount(), "count", n.getCount()));
		}
		List<Map<String, Object>> trend = new ArrayList<>();
		YearMonth first = ym.minusMonths(in.getTrendLabels().size() - 1L);
		for (int i = 0; i < in.getTrendLabels().size(); i++) {
			YearMonth m = first.plusMonths(i);
			trend.add(ApiViews.map("month", m.toString(), "label", m.format(MONTH_SHORT),
					"spending", in.getTrendSpending().get(i), "income", in.getTrendIncome().get(i)));
		}
		return ResponseEntity.ok(ApiViews.map(
				"month", in.getMonthValue(),
				"monthLabel", in.getMonthLabel(),
				"totalSpent", in.getTotalSpent(),
				"totalIncome", in.getTotalIncome(),
				"netCashFlow", in.getNetCashFlow(),
				"transactionCount", in.getTransactionCount(),
				"budgets", budgets,
				"spendingByCategory", byCategory,
				"topMerchants", merchants,
				"trend", trend));
	}

	@GetMapping("/api/v1/insights/months")
	public ResponseEntity<?> months() {
		List<String> list = new ArrayList<>();
		for (YearMonth m : budgetService.selectableMonths()) list.add(m.toString());
		return ResponseEntity.ok(list);
	}

	@GetMapping("/api/v1/budgets/categories")
	public ResponseEntity<?> categories() {
		List<Map<String, Object>> list = new ArrayList<>();
		for (TransactionCategory c : budgetService.getBudgetableCategories()) list.add(ApiViews.map("code", c.getCode(), "name", c.getName()));
		return ResponseEntity.ok(list);
	}

	/* Creates the category's budget or updates its limit. */
	@PutMapping("/api/v1/budgets/{categoryCode}")
	public ResponseEntity<?> save(@PathVariable String categoryCode, @RequestBody BudgetRequest body) {
		Users user = getAuthenticatedUser();
		boolean created = budgetService.saveBudget(user, categoryCode, ApiViews.text(body == null ? null : body.monthlyLimit()));
		return ResponseEntity.status(created ? 201 : 200).body(ApiViews.map("categoryCode", categoryCode.trim().toUpperCase(Locale.ROOT),
				"monthlyLimit", ApiViews.money(body.monthlyLimit()), "created", created));
	}

	@DeleteMapping("/api/v1/budgets/{id}")
	public ResponseEntity<?> delete(@PathVariable Long id) {
		budgetService.deleteBudget(getAuthenticatedUser(), id);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/api/v1/recurring")
	public ResponseEntity<?> recurring() {
		RecurringChargeService.Summary s = recurringService.getSummary(getAuthenticatedUser());
		List<Map<String, Object>> charges = new ArrayList<>();
		for (RecurringCharge c : s.getCharges()) {
			charges.add(ApiViews.map(
					"name", c.getName(),
					"categoryName", c.getCategoryName(),
					"accountName", c.getAccountName(),
					"frequency", c.getFrequency().name(),
					"frequencyLabel", c.getFrequency().getLabel(),
					"occurrences", c.getOccurrences(),
					"lastAmount", c.getLastAmount(),
					"averageAmount", c.getAverageAmount(),
					"priceChange", c.getPriceChange(),
					"priceIncreased", c.isPriceIncreased(),
					"firstDate", c.getFirstDate(),
					"lastDate", c.getLastDate(),
					"nextExpectedDate", c.isActive() ? c.getNextExpectedDate() : null,
					"active", c.isActive(),
					"monthlyCost", c.getMonthlyCost(),
					"annualCost", c.getAnnualCost(),
					"lastTransactionId", c.getLastTransactionId()));
		}
		return ResponseEntity.ok(ApiViews.map(
				"activeCount", s.getActiveCount(),
				"priceIncreaseCount", s.getPriceIncreaseCount(),
				"monthlyTotal", s.getMonthlyTotal(),
				"annualTotal", s.getAnnualTotal(),
				"charges", charges));
	}

	record BudgetRequest(BigDecimal monthlyLimit) {}
}
