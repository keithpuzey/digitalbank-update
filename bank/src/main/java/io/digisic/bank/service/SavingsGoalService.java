package io.digisic.bank.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.SavingsGoal;
import io.digisic.bank.model.enums.NotificationType;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.repository.SavingsGoalRepository;
import io.digisic.bank.util.MoneyInput;

/*
 * Savings goals: a named target tracked against a linked savings account.
 * Contributions/withdrawals move real money via AccountService.transfer.
 * Validation failures throw IllegalArgumentException with a user-facing message.
 */
@Service
public class SavingsGoalService implements UserDataCleanup {

	public static final BigDecimal MAX_TARGET = new BigDecimal("1000000");
	public static final int MAX_NAME_LENGTH = 40;

	/* Font Awesome 4.7 icon -> label */
	public static final Map<String, String> ICONS = new LinkedHashMap<>();
	static {
		ICONS.put("plane", "Travel");
		ICONS.put("home", "Home");
		ICONS.put("car", "Car");
		ICONS.put("graduation-cap", "Education");
		ICONS.put("gift", "Gifts");
		ICONS.put("heart", "Wedding & Family");
		ICONS.put("shield", "Emergency Fund");
	}

	@Autowired
	private NotificationService notificationService;

	@Autowired
	private SavingsGoalRepository goalRepository;

	@Autowired
	private AccountService accountService;

	@Autowired
	private AuditService auditService;

	/* Result of a contribution, so the controller can celebrate completion */
	public static class ContributionResult {
		private final SavingsGoal goal;
		private final boolean justCompleted;
		ContributionResult(SavingsGoal goal, boolean justCompleted) {
			this.goal = goal;
			this.justCompleted = justCompleted;
		}
		public SavingsGoal getGoal() { return goal; }
		public boolean isJustCompleted() { return justCompleted; }
	}

	/* Display model for a goal card */
	public static class GoalView {
		private final SavingsGoal goal;
		private final Account account;
		private final int percent;
		private final BigDecimal remaining;
		private final Long daysRemaining;
		private final BigDecimal monthlyNeeded;
		private final String iconLabel;

		GoalView(SavingsGoal goal, Account account, LocalDate today) {
			this.goal = goal;
			this.account = account;
			this.iconLabel = ICONS.getOrDefault(goal.getIcon(), "Goal");
			BigDecimal target = goal.getTargetAmount();
			BigDecimal saved = goal.getSavedAmount();
			this.remaining = target.subtract(saved).max(BigDecimal.ZERO);
			this.percent = saved.multiply(BigDecimal.valueOf(100))
					.divide(target, 0, RoundingMode.DOWN).min(BigDecimal.valueOf(100)).intValue();
			if (goal.getTargetDate() != null && !goal.isCompleted()) {
				long days = ChronoUnit.DAYS.between(today, goal.getTargetDate());
				this.daysRemaining = days;
				if (days > 0) {
					long months = Math.max(1, (long) Math.ceil(days / 30.4375));
					this.monthlyNeeded = remaining.divide(BigDecimal.valueOf(months), 2, RoundingMode.UP);
				} else {
					this.monthlyNeeded = remaining;
				}
			} else {
				this.daysRemaining = null;
				this.monthlyNeeded = null;
			}
		}

		public SavingsGoal getGoal() { return goal; }
		public Account getAccount() { return account; }
		public int getPercent() { return percent; }
		public BigDecimal getRemaining() { return remaining; }
		public Long getDaysRemaining() { return daysRemaining; }
		public BigDecimal getMonthlyNeeded() { return monthlyNeeded; }
		public String getIconLabel() { return iconLabel; }
		public boolean isOverdue() { return daysRemaining != null && daysRemaining < 0; }
		public boolean isAccountAvailable() { return account != null; }
		public String getProgressClass() {
			if (goal.isCompleted()) return "";
			if (isOverdue()) return "danger";
			return "";
		}
	}

	public List<SavingsGoal> getGoals(Users user) {
		return goalRepository.findByUsernameOrderByCreatedDateAsc(user.getUsername());
	}

	public List<GoalView> getGoalViews(Users user) {
		LocalDate today = LocalDate.now();
		List<Account> savings = accountService.getSavingsAccounts(user);
		List<GoalView> views = new ArrayList<>();
		for (SavingsGoal g : getGoals(user)) {
			views.add(new GoalView(g, findById(savings, g.getAccountId()), today));
		}
		return views;
	}

	@Transactional
	public SavingsGoal createGoal(Users user, String name, String icon, String targetRaw,
								  String targetDateRaw, Long savingsAccountId) {
		String trimmed = name == null ? "" : name.trim();
		if (trimmed.isEmpty() || trimmed.length() > MAX_NAME_LENGTH) {
			throw new IllegalArgumentException("Goal name must be between 1 and " + MAX_NAME_LENGTH + " characters.");
		}
		if (icon == null || !ICONS.containsKey(icon)) {
			throw new IllegalArgumentException("Please choose a goal category.");
		}
		BigDecimal target = MoneyInput.parse(targetRaw, "Target amount", MAX_TARGET);

		LocalDate targetDate = null;
		if (targetDateRaw != null && !targetDateRaw.isBlank()) {
			try {
				targetDate = LocalDate.parse(targetDateRaw.trim());
			} catch (DateTimeParseException e) {
				throw new IllegalArgumentException("Target date must be a valid date (YYYY-MM-DD).");
			}
			if (!targetDate.isAfter(LocalDate.now())) {
				throw new IllegalArgumentException("Target date must be in the future.");
			}
		}

		Account savings = requireOwnedSavings(user, savingsAccountId);

		SavingsGoal goal = new SavingsGoal();
		goal.setUsername(user.getUsername());
		goal.setName(trimmed);
		goal.setIcon(icon);
		goal.setTargetAmount(target);
		goal.setTargetDate(targetDate);
		goal.setAccountId(savings.getId());
		goal.setSavedAmount(BigDecimal.ZERO.setScale(2));
		goal.setCreatedDate(new Date());
		goal.setStatus(SavingsGoal.Status.ACTIVE);
		goal = goalRepository.save(goal);

		auditService.record(AuditService.SAVINGS_GOAL, "goal:" + goal.getId(),
				"Created goal '" + trimmed + "' target $" + target + " linked to account " + savings.getAccountNumber());
		return goal;
	}

	@Transactional
	public ContributionResult contribute(Users user, Long goalId, Long checkingAccountId, String amountRaw) {
		SavingsGoal goal = requireOwnedGoal(user, goalId);
		Account savings = requireLinkedSavings(user, goal);
		Account checking = requireOwnedChecking(user, checkingAccountId);
		BigDecimal amount = MoneyInput.parse(amountRaw, "Contribution amount", MAX_TARGET);

		if (checking.getCurrentBalance().compareTo(amount) < 0) {
			throw new IllegalArgumentException("Insufficient funds: " + checking.getName()
					+ " has an available balance of $" + money(checking.getCurrentBalance()) + ".");
		}

		AccountTransaction tx = new AccountTransaction();
		tx.setAmount(amount);
		tx.setTransactionDate(new Date());
		accountService.transfer(checking, savings, tx);

		boolean wasCompleted = goal.isCompleted();
		goal.setSavedAmount(goal.getSavedAmount().add(amount));
		if (goal.getSavedAmount().compareTo(goal.getTargetAmount()) >= 0) {
			goal.setStatus(SavingsGoal.Status.COMPLETED);
		}
		goal = goalRepository.save(goal);
		if (goal.isCompleted() && !wasCompleted) {
			notificationService.notify(user, NotificationType.GOAL, "You reached your \"" + goal.getName()
					+ "\" savings goal of $" + money(goal.getTargetAmount()) + ". Congratulations!", "/goals");
		}

		auditService.record(AuditService.SAVINGS_GOAL, "goal:" + goal.getId(),
				"Contributed $" + amount + " from account " + checking.getAccountNumber()
				+ " to account " + savings.getAccountNumber() + (goal.isCompleted() && !wasCompleted ? " (goal completed)" : ""));
		return new ContributionResult(goal, goal.isCompleted() && !wasCompleted);
	}

	@Transactional
	public SavingsGoal withdraw(Users user, Long goalId, Long checkingAccountId, String amountRaw) {
		SavingsGoal goal = requireOwnedGoal(user, goalId);
		Account savings = requireLinkedSavings(user, goal);
		Account checking = requireOwnedChecking(user, checkingAccountId);
		BigDecimal amount = MoneyInput.parse(amountRaw, "Withdrawal amount", MAX_TARGET);

		if (amount.compareTo(goal.getSavedAmount()) > 0) {
			throw new IllegalArgumentException("You can withdraw at most $" + money(goal.getSavedAmount())
					+ " (the amount saved toward this goal).");
		}
		if (amount.compareTo(savings.getCurrentBalance()) > 0) {
			throw new IllegalArgumentException("Insufficient funds: " + savings.getName()
					+ " has an available balance of $" + money(savings.getCurrentBalance()) + ".");
		}

		AccountTransaction tx = new AccountTransaction();
		tx.setAmount(amount);
		tx.setTransactionDate(new Date());
		accountService.transfer(savings, checking, tx);

		goal.setSavedAmount(goal.getSavedAmount().subtract(amount));
		if (goal.getSavedAmount().compareTo(goal.getTargetAmount()) < 0) {
			goal.setStatus(SavingsGoal.Status.ACTIVE);
		}
		goal = goalRepository.save(goal);

		auditService.record(AuditService.SAVINGS_GOAL, "goal:" + goal.getId(),
				"Withdrew $" + amount + " from account " + savings.getAccountNumber()
				+ " to account " + checking.getAccountNumber());
		return goal;
	}

	@Transactional
	public SavingsGoal deleteGoal(Users user, Long goalId) {
		SavingsGoal goal = requireOwnedGoal(user, goalId);
		goalRepository.delete(goal);
		auditService.record(AuditService.SAVINGS_GOAL, "goal:" + goal.getId(),
				"Deleted goal '" + goal.getName() + "' (saved $" + goal.getSavedAmount() + " remains in savings)");
		return goal;
	}

	@Override
	@Transactional
	public void deleteUserData(Users user) {
		goalRepository.deleteByUsername(user.getUsername());
	}

	/* ---------- helpers ---------- */

	private SavingsGoal requireOwnedGoal(Users user, Long goalId) {
		if (goalId == null) {
			throw new IllegalArgumentException("Savings goal not found.");
		}
		return goalRepository.findByIdAndUsername(goalId, user.getUsername())
				.orElseThrow(() -> new IllegalArgumentException("Savings goal not found."));
	}

	private Account requireOwnedSavings(Users user, Long accountId) {
		Account acct = findById(accountService.getSavingsAccounts(user), accountId);
		if (acct == null) {
			throw new IllegalArgumentException("Please select one of your savings accounts.");
		}
		return acct;
	}

	private Account requireLinkedSavings(Users user, SavingsGoal goal) {
		Account acct = findById(accountService.getSavingsAccounts(user), goal.getAccountId());
		if (acct == null) {
			throw new IllegalArgumentException("The savings account linked to this goal is no longer available.");
		}
		return acct;
	}

	private Account requireOwnedChecking(Users user, Long accountId) {
		Account acct = findById(accountService.getCheckingAccounts(user), accountId);
		if (acct == null) {
			throw new IllegalArgumentException("Please select one of your checking accounts.");
		}
		return acct;
	}

	private static Account findById(List<Account> accounts, Long id) {
		if (id == null) return null;
		for (Account a : accounts) {
			if (id.equals(a.getId())) return a;
		}
		return null;
	}

	private static String money(BigDecimal v) {
		return String.format("%,.2f", v);
	}
}
