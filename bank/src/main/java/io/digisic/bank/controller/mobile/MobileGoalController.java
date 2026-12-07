package io.digisic.bank.controller.mobile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import io.digisic.bank.controller.CommonController;
import io.digisic.bank.model.SavingsGoal;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.IdempotencyService;
import io.digisic.bank.service.SavingsGoalService;
import io.digisic.bank.service.SavingsGoalService.ContributionResult;
import io.digisic.bank.service.SavingsGoalService.GoalView;

/* Savings goals: contributions and withdrawals move real money between checking and the linked savings account. */
@RestController
public class MobileGoalController extends CommonController {

	@Autowired private SavingsGoalService goalService;
	@Autowired private IdempotencyService idempotency;

	@GetMapping("/api/v1/goals")
	public ResponseEntity<?> goals() {
		List<Map<String, Object>> list = new ArrayList<>();
		for (GoalView v : goalService.getGoalViews(getAuthenticatedUser())) list.add(view(v));
		return ResponseEntity.ok(list);
	}

	@GetMapping("/api/v1/goals/icons")
	public ResponseEntity<?> icons() {
		return ResponseEntity.ok(SavingsGoalService.ICONS);
	}

	@PostMapping("/api/v1/goals")
	public ResponseEntity<?> create(@RequestBody GoalRequest body) {
		Users user = getAuthenticatedUser();
		GoalRequest b = body == null ? new GoalRequest(null, null, null, null, null) : body;
		SavingsGoal g = goalService.createGoal(user, b.name(), b.icon(), ApiViews.text(b.targetAmount()), b.targetDate(), b.savingsAccountId());
		return ResponseEntity.status(HttpStatus.CREATED).body(view(user, g.getId()));
	}

	@PostMapping("/api/v1/goals/{id}/contribute")
	public ResponseEntity<?> contribute(@PathVariable Long id, @RequestBody MoneyRequest body,
										@RequestHeader(value = IdempotencyService.HEADER, required = false) String key) {
		Users user = getAuthenticatedUser();
		MoneyRequest b = body == null ? new MoneyRequest(null, null) : body;
		return idempotency.execute(user.getUsername(), key, () -> {
			ContributionResult r = goalService.contribute(user, id, b.checkingAccountId(), ApiViews.text(b.amount()));
			return ResponseEntity.ok(ApiViews.map("goal", view(user, r.getGoal().getId()), "justCompleted", r.isJustCompleted()));
		});
	}

	@PostMapping("/api/v1/goals/{id}/withdraw")
	public ResponseEntity<?> withdraw(@PathVariable Long id, @RequestBody MoneyRequest body,
									  @RequestHeader(value = IdempotencyService.HEADER, required = false) String key) {
		Users user = getAuthenticatedUser();
		MoneyRequest b = body == null ? new MoneyRequest(null, null) : body;
		return idempotency.execute(user.getUsername(), key, () -> {
			SavingsGoal g = goalService.withdraw(user, id, b.checkingAccountId(), ApiViews.text(b.amount()));
			return ResponseEntity.ok(view(user, g.getId()));
		});
	}

	@DeleteMapping("/api/v1/goals/{id}")
	public ResponseEntity<?> delete(@PathVariable Long id) {
		goalService.deleteGoal(getAuthenticatedUser(), id);
		return ResponseEntity.noContent().build();
	}

	private Map<String, Object> view(Users user, Long goalId) {
		return goalService.getGoalViews(user).stream().filter(v -> v.getGoal().getId().equals(goalId))
				.findFirst().map(MobileGoalController::view).orElse(null);
	}

	private static Map<String, Object> view(GoalView v) {
		SavingsGoal g = v.getGoal();
		return ApiViews.map(
				"id", g.getId(),
				"name", g.getName(),
				"icon", g.getIcon(),
				"iconLabel", v.getIconLabel(),
				"targetAmount", ApiViews.money(g.getTargetAmount()),
				"savedAmount", ApiViews.money(g.getSavedAmount()),
				"percent", v.getPercent(),
				"remaining", ApiViews.money(v.getRemaining()),
				"targetDate", g.getTargetDate(),
				"daysRemaining", v.getDaysRemaining(),
				"monthlyNeeded", ApiViews.money(v.getMonthlyNeeded()),
				"overdue", v.isOverdue(),
				"status", g.getStatus().name(),
				"accountId", g.getAccountId(),
				"accountName", v.getAccount() == null ? null : v.getAccount().getName());
	}

	record GoalRequest(String name, String icon, BigDecimal targetAmount, String targetDate, Long savingsAccountId) {}

	record MoneyRequest(Long checkingAccountId, BigDecimal amount) {}
}
