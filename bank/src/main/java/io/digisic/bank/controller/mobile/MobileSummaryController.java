package io.digisic.bank.controller.mobile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.digisic.bank.controller.CommonController;
import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.AccountService;
import io.digisic.bank.service.CurrencyService;
import io.digisic.bank.service.CurrencyService.Ccy;
import io.digisic.bank.service.NotificationService;
import io.digisic.bank.util.Constants;
import io.digisic.bank.util.TransactionOrder;

/* Mobile home screen and display-currency endpoints. */
@RestController
public class MobileSummaryController extends CommonController {

	@Autowired private AccountService accountService;
	@Autowired private NotificationService notificationService;
	@Autowired private CurrencyService currencyService;

	@GetMapping("/api/v1/me/summary")
	public ResponseEntity<?> summary() {
		Users user = getAuthenticatedUser();
		List<Account> accounts = accountService.getAllAccountsUser(user);
		BigDecimal total = BigDecimal.ZERO;
		List<AccountTransaction> recent = new ArrayList<>();
		List<Map<String, Object>> accountViews = new ArrayList<>();
		for (Account a : accounts) {
			accountViews.add(ApiViews.account(a));
			String category = a.getAccountType() == null ? null : a.getAccountType().getCategory();
			if (Constants.ACCT_CHK_CAT.equals(category) || Constants.ACCT_SAV_CAT.equals(category)) {
				total = total.add(a.getCurrentBalance());
				if (a.getAccountTransactionList() != null) recent.addAll(a.getAccountTransactionList());
			}
		}
		List<Map<String, Object>> recentViews = new ArrayList<>();
		for (AccountTransaction t : TransactionOrder.newestFirst(recent)) {
			if (recentViews.size() == 5) break;
			recentViews.add(ApiViews.transaction(t));
		}
		return ResponseEntity.ok(ApiViews.map(
				"firstName", user.getUserProfile() == null ? null : user.getUserProfile().getFirstName(),
				"totalBalance", ApiViews.money(total),
				"accounts", accountViews,
				"unreadNotifications", notificationService.unreadCount(user),
				"displayCurrency", currencyService.code(),
				"recentTransactions", recentViews));
	}

	@GetMapping("/api/v1/currencies")
	public ResponseEntity<?> currencies() {
		List<Map<String, Object>> list = new ArrayList<>();
		for (Ccy c : currencyService.getOptions()) {
			list.add(ApiViews.map("code", c.getCode(), "symbol", c.getSymbol(), "label", c.getLabel(),
					"flag", c.getFlag(), "decimals", c.getDecimals(), "unitsPerUsd", currencyService.rate(c)));
		}
		return ResponseEntity.ok(list);
	}

	@GetMapping("/api/v1/user/currency")
	public ResponseEntity<?> getCurrency() {
		return ResponseEntity.ok(ApiViews.map("code", currencyService.code()));
	}

	@PutMapping("/api/v1/user/currency")
	public ResponseEntity<?> setCurrency(@RequestBody CurrencyRequest body) {
		Ccy c = currencyService.setPreference(getAuthenticatedUser().getUsername(), body == null ? null : body.code());
		return ResponseEntity.ok(ApiViews.map("code", c.getCode()));
	}

	record CurrencyRequest(String code) {}
}
