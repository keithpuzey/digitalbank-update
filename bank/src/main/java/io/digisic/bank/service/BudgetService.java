package io.digisic.bank.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.Budget;
import io.digisic.bank.model.TransactionCategory;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.repository.BudgetRepository;
import io.digisic.bank.repository.InsightsTransactionRepository;
import io.digisic.bank.util.Constants;
import io.digisic.bank.util.MoneyInput;

/*
 * Monthly budgets per transaction category plus spending insights.
 *
 * Spending = debits (negative amounts) across the user's checking and savings accounts,
 * income = credits (positive amounts); internal transfers (type TRN) are excluded from both.
 */
@Service
public class BudgetService implements UserDataCleanup {

	public static final BigDecimal MAX_LIMIT = new BigDecimal("100000");
	public static final int MONTHS_SELECTABLE = 12;
	public static final int TREND_MONTHS = 6;
	public static final int TOP_DESCRIPTIONS = 5;

	private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US);
	private static final DateTimeFormatter MONTH_SHORT = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US);

	@Autowired
	private BudgetRepository budgetRepository;

	@Autowired
	private InsightsTransactionRepository insightsRepository;

	@Autowired
	private AccountService accountService;

	@Autowired
	private AuditService auditService;

	/* ---------- view models ---------- */

	public static class BudgetLine {
		private final Budget budget;
		private final String categoryName;
		private final BigDecimal spent;
		private final int percent;

		BudgetLine(Budget budget, String categoryName, BigDecimal spent) {
			this.budget = budget;
			this.categoryName = categoryName;
			this.spent = spent;
			this.percent = spent.multiply(BigDecimal.valueOf(100))
					.divide(budget.getMonthlyLimit(), 0, RoundingMode.HALF_UP).intValue();
		}

		public Budget getBudget() { return budget; }
		public String getCategoryName() { return categoryName; }
		public BigDecimal getSpent() { return spent; }
		public BigDecimal getLimit() { return budget.getMonthlyLimit(); }
		public int getPercent() { return percent; }
		public int getBarWidth() { return Math.min(100, percent); }
		public boolean isOver() { return spent.compareTo(budget.getMonthlyLimit()) > 0; }
		public BigDecimal getRemaining() { return budget.getMonthlyLimit().subtract(spent).max(BigDecimal.ZERO); }
		public BigDecimal getOverBy() { return spent.subtract(budget.getMonthlyLimit()).max(BigDecimal.ZERO); }
		public String getStatusClass() {
			if (isOver()) return "danger";
			if (percent >= 80) return "warning";
			return "";
		}
	}

	public static class NamedAmount {
		private final String code;
		private final String name;
		private final BigDecimal amount;
		private final int count;
		NamedAmount(String code, String name, BigDecimal amount, int count) {
			this.code = code;
			this.name = name;
			this.amount = amount;
			this.count = count;
		}
		public String getCode() { return code; }
		public String getName() { return name; }
		public BigDecimal getAmount() { return amount; }
		public int getCount() { return count; }
	}

	public static class Insights {
		private YearMonth month;
		private String monthLabel;
		private BigDecimal totalSpent = BigDecimal.ZERO;
		private BigDecimal totalIncome = BigDecimal.ZERO;
		private int transactionCount;
		private List<BudgetLine> budgets = new ArrayList<>();
		private List<NamedAmount> spendingByCategory = new ArrayList<>();
		private List<NamedAmount> topDescriptions = new ArrayList<>();
		private List<String> trendLabels = new ArrayList<>();
		private List<BigDecimal> trendSpending = new ArrayList<>();
		private List<BigDecimal> trendIncome = new ArrayList<>();

		public YearMonth getMonth() { return month; }
		public String getMonthValue() { return month.toString(); }
		public String getMonthLabel() { return monthLabel; }
		public BigDecimal getTotalSpent() { return totalSpent; }
		public BigDecimal getTotalIncome() { return totalIncome; }
		public BigDecimal getNetCashFlow() { return totalIncome.subtract(totalSpent); }
		public int getTransactionCount() { return transactionCount; }
		public List<BudgetLine> getBudgets() { return budgets; }
		public long getBudgetsOnTrack() { return budgets.stream().filter(b -> !b.isOver()).count(); }
		public long getBudgetsOver() { return budgets.stream().filter(BudgetLine::isOver).count(); }
		public List<NamedAmount> getSpendingByCategory() { return spendingByCategory; }
		public List<NamedAmount> getTopDescriptions() { return topDescriptions; }
		public List<String> getTrendLabels() { return trendLabels; }
		public List<BigDecimal> getTrendSpending() { return trendSpending; }
		public List<BigDecimal> getTrendIncome() { return trendIncome; }
		public List<String> getCategoryChartLabels() { return spendingByCategory.stream().map(NamedAmount::getName).toList(); }
		public List<BigDecimal> getCategoryChartValues() { return spendingByCategory.stream().map(NamedAmount::getAmount).toList(); }
	}

	/* ---------- month selection ---------- */

	/* Current month followed by the previous 11 months (newest first). */
	public List<YearMonth> selectableMonths() {
		List<YearMonth> months = new ArrayList<>();
		YearMonth m = YearMonth.now();
		for (int i = 0; i < MONTHS_SELECTABLE; i++) {
			months.add(m.minusMonths(i));
		}
		return months;
	}

	public Map<String, String> selectableMonthOptions() {
		Map<String, String> opts = new LinkedHashMap<>();
		for (YearMonth m : selectableMonths()) {
			opts.put(m.toString(), m.format(MONTH_LABEL));
		}
		return opts;
	}

	/* Returns the requested month if valid and selectable, else null. Blank -> current month. */
	public YearMonth parseMonth(String raw) {
		if (raw == null || raw.isBlank()) return YearMonth.now();
		try {
			YearMonth ym = YearMonth.parse(raw.trim());
			return selectableMonths().contains(ym) ? ym : null;
		} catch (Exception e) {
			return null;
		}
	}

	/* ---------- budgets CRUD ---------- */

	public List<TransactionCategory> getBudgetableCategories() {
		List<TransactionCategory> cats = new ArrayList<>();
		for (TransactionCategory c : accountService.getTransactionCategory()) {
			if (!Constants.ACCT_TRAN_CAT_INC_CODE.equals(c.getCode())) cats.add(c);
		}
		cats.sort(Comparator.comparing(TransactionCategory::getName));
		return cats;
	}

	/* Creates the budget for the category, or updates its limit if it already exists. Returns true if created. */
	@Transactional
	public boolean saveBudget(Users user, String categoryCode, String limitRaw) {
		TransactionCategory category = categoryCode == null ? null
				: accountService.getTransactionCategoryByCode(categoryCode.trim());
		if (category == null) {
			throw new IllegalArgumentException("Please choose a valid spending category.");
		}
		if (Constants.ACCT_TRAN_CAT_INC_CODE.equals(category.getCode())) {
			throw new IllegalArgumentException("Income can't be budgeted. Please choose a spending category.");
		}
		BigDecimal limit = MoneyInput.parse(limitRaw, "Monthly limit", MAX_LIMIT);

		Budget budget = budgetRepository.findByUsernameAndCategoryCode(user.getUsername(), category.getCode()).orElse(null);
		boolean created = budget == null;
		if (created) {
			budget = new Budget(user.getUsername(), category.getCode(), limit);
		} else {
			budget.setMonthlyLimit(limit);
		}
		budget = budgetRepository.save(budget);
		auditService.record(AuditService.BUDGET, "budget:" + budget.getId(),
				(created ? "Created" : "Updated") + " budget " + category.getCode() + " limit $" + limit);
		return created;
	}

	@Transactional
	public String deleteBudget(Users user, Long budgetId) {
		Budget budget = budgetId == null ? null
				: budgetRepository.findByIdAndUsername(budgetId, user.getUsername()).orElse(null);
		if (budget == null) {
			throw new IllegalArgumentException("Budget not found.");
		}
		budgetRepository.delete(budget);
		auditService.record(AuditService.BUDGET, "budget:" + budget.getId(),
				"Deleted budget " + budget.getCategoryCode());
		return categoryName(budget.getCategoryCode());
	}

	@Override
	@Transactional
	public void deleteUserData(Users user) {
		budgetRepository.deleteByUsername(user.getUsername());
	}

	/* ---------- insights ---------- */

	@Transactional(readOnly = true)
	public Insights getInsights(Users user, YearMonth month) {
		Insights in = new Insights();
		in.month = month;
		in.monthLabel = month.format(MONTH_LABEL);

		List<Account> accounts = userAccounts(user);
		YearMonth trendStart = month.minusMonths(TREND_MONTHS - 1);
		List<AccountTransaction> txs = accounts.isEmpty() ? List.of()
				: insightsRepository.findByAccountInAndTransactionDateGreaterThanEqualAndTransactionDateLessThan(
						accounts, startOf(trendStart), startOf(month.plusMonths(1)));

		Map<YearMonth, BigDecimal[]> trend = new LinkedHashMap<>();
		for (int i = 0; i < TREND_MONTHS; i++) {
			trend.put(trendStart.plusMonths(i), new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO });
		}

		Map<String, BigDecimal> byCategory = new LinkedHashMap<>();
		Map<String, Integer> byCategoryCount = new LinkedHashMap<>();
		Map<String, BigDecimal> byDescription = new LinkedHashMap<>();
		Map<String, Integer> byDescriptionCount = new LinkedHashMap<>();

		for (AccountTransaction t : txs) {
			if (t.getAmount() == null || t.getTransactionDate() == null || isInternalTransfer(t)) continue;
			YearMonth txMonth = YearMonth.from(Instant.ofEpochMilli(t.getTransactionDate().getTime()).atZone(ZoneId.systemDefault()));
			BigDecimal[] bucket = trend.get(txMonth);
			if (bucket == null) continue;

			int sign = t.getAmount().signum();
			BigDecimal abs = t.getAmount().abs();
			if (sign < 0) bucket[0] = bucket[0].add(abs);
			else if (sign > 0) bucket[1] = bucket[1].add(abs);

			if (!txMonth.equals(month) || sign == 0) continue;
			in.transactionCount++;
			if (sign > 0) {
				in.totalIncome = in.totalIncome.add(abs);
			} else {
				in.totalSpent = in.totalSpent.add(abs);
				String code = t.getTransactionCategory() != null ? t.getTransactionCategory().getCode()
						: Constants.ACCT_TRAN_CAT_MISC_CODE;
				byCategory.merge(code, abs, BigDecimal::add);
				byCategoryCount.merge(code, 1, Integer::sum);
				String desc = t.getDescription() == null || t.getDescription().isBlank()
						? "(No description)" : t.getDescription().trim();
				byDescription.merge(desc, abs, BigDecimal::add);
				byDescriptionCount.merge(desc, 1, Integer::sum);
			}
		}

		for (Map.Entry<YearMonth, BigDecimal[]> e : trend.entrySet()) {
			in.trendLabels.add(e.getKey().format(MONTH_SHORT));
			in.trendSpending.add(e.getValue()[0].setScale(2, RoundingMode.HALF_UP));
			in.trendIncome.add(e.getValue()[1].setScale(2, RoundingMode.HALF_UP));
		}

		Map<String, String> catNames = categoryNames();
		byCategory.forEach((code, amt) -> in.spendingByCategory.add(new NamedAmount(code,
				catNames.getOrDefault(code, code), amt.setScale(2, RoundingMode.HALF_UP), byCategoryCount.get(code))));
		in.spendingByCategory.sort(Comparator.comparing(NamedAmount::getAmount).reversed());

		byDescription.forEach((desc, amt) -> in.topDescriptions.add(new NamedAmount(null, desc,
				amt.setScale(2, RoundingMode.HALF_UP), byDescriptionCount.get(desc))));
		in.topDescriptions.sort(Comparator.comparing(NamedAmount::getAmount).reversed());
		if (in.topDescriptions.size() > TOP_DESCRIPTIONS) {
			in.topDescriptions = new ArrayList<>(in.topDescriptions.subList(0, TOP_DESCRIPTIONS));
		}

		for (Budget b : budgetRepository.findByUsername(user.getUsername())) {
			BigDecimal spent = byCategory.getOrDefault(b.getCategoryCode(), BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
			in.budgets.add(new BudgetLine(b, catNames.getOrDefault(b.getCategoryCode(), b.getCategoryCode()), spent));
		}
		in.budgets.sort(Comparator.comparing(BudgetLine::getCategoryName));

		in.totalSpent = in.totalSpent.setScale(2, RoundingMode.HALF_UP);
		in.totalIncome = in.totalIncome.setScale(2, RoundingMode.HALF_UP);
		return in;
	}

	/* ---------- helpers ---------- */

	private List<Account> userAccounts(Users user) {
		Map<Long, Account> unique = new LinkedHashMap<>();
		for (Account a : accountService.getCheckingAccounts(user)) unique.put(a.getId(), a);
		for (Account a : accountService.getSavingsAccounts(user)) unique.put(a.getId(), a);
		return new ArrayList<>(unique.values());
	}

	private static boolean isInternalTransfer(AccountTransaction t) {
		return t.getTransactionType() != null
				&& Constants.ACCT_TRAN_TYPE_XFER_CODE.equals(t.getTransactionType().getCode());
	}

	private static Date startOf(YearMonth m) {
		return Date.from(m.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
	}

	private Map<String, String> categoryNames() {
		Map<String, String> names = new LinkedHashMap<>();
		for (TransactionCategory c : accountService.getTransactionCategory()) {
			names.put(c.getCode(), c.getName());
		}
		return names;
	}

	private String categoryName(String code) {
		return categoryNames().getOrDefault(code, code);
	}
}
