package io.digisic.bank.controller.mobile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.digisic.bank.controller.CommonController;
import io.digisic.bank.model.Account;
import io.digisic.bank.model.DebitCard;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.CardService;

/* Debit card controls. Only masked card numbers are ever returned. */
@RestController
public class MobileCardController extends CommonController {

	@Autowired private CardService cardService;

	@GetMapping("/api/v1/cards")
	public ResponseEntity<?> cards() {
		Users user = getAuthenticatedUser();
		cardService.issueMissingCards(user);
		Map<Long, Account> accounts = cardService.checkingAccounts(user);
		List<Map<String, Object>> list = new ArrayList<>();
		for (DebitCard c : cardService.getCards(user)) list.add(view(c, accounts.get(c.getAccountId())));
		return ResponseEntity.ok(list);
	}

	@PostMapping("/api/v1/cards/{id}/freeze")
	public ResponseEntity<?> freeze(@PathVariable Long id) {
		Users user = getAuthenticatedUser();
		return ResponseEntity.ok(view(user, cardService.freeze(user, id)));
	}

	@PostMapping("/api/v1/cards/{id}/unfreeze")
	public ResponseEntity<?> unfreeze(@PathVariable Long id) {
		Users user = getAuthenticatedUser();
		return ResponseEntity.ok(view(user, cardService.unfreeze(user, id)));
	}

	/* Omitted switches keep their current value. */
	@PutMapping("/api/v1/cards/{id}/controls")
	public ResponseEntity<?> controls(@PathVariable Long id, @RequestBody ControlsRequest body) {
		Users user = getAuthenticatedUser();
		DebitCard c = cardService.getOwnedCard(user, id);
		ControlsRequest b = body == null ? new ControlsRequest(null, null, null, null) : body;
		cardService.updateControls(user, id,
				b.online() != null ? b.online() : c.isOnlinePurchases(),
				b.international() != null ? b.international() : c.isInternationalUse(),
				b.atm() != null ? b.atm() : c.isAtmWithdrawals(),
				b.contactless() != null ? b.contactless() : c.isContactless());
		return ResponseEntity.ok(view(user, cardService.getOwnedCard(user, id)));
	}

	/* Omitted limits keep their current value. */
	@PutMapping("/api/v1/cards/{id}/limits")
	public ResponseEntity<?> limits(@PathVariable Long id, @RequestBody LimitsRequest body) {
		Users user = getAuthenticatedUser();
		DebitCard c = cardService.getOwnedCard(user, id);
		LimitsRequest b = body == null ? new LimitsRequest(null, null) : body;
		cardService.updateLimits(user, id,
				ApiViews.text(b.dailySpendLimit() != null ? b.dailySpendLimit() : c.getDailySpendLimit()),
				ApiViews.text(b.dailyAtmLimit() != null ? b.dailyAtmLimit() : c.getDailyAtmLimit()));
		return ResponseEntity.ok(view(user, cardService.getOwnedCard(user, id)));
	}

	/* Report lost or stolen: cancels the card and returns its replacement. */
	@PostMapping("/api/v1/cards/{id}/replace")
	public ResponseEntity<?> replace(@PathVariable Long id) {
		Users user = getAuthenticatedUser();
		return ResponseEntity.ok(view(user, cardService.replace(user, id)));
	}

	private Map<String, Object> view(Users user, DebitCard c) {
		return view(c, cardService.checkingAccounts(user).get(c.getAccountId()));
	}

	private static Map<String, Object> view(DebitCard c, Account account) {
		return ApiViews.map(
				"id", c.getId(),
				"accountId", c.getAccountId(),
				"accountName", account == null ? null : account.getName(),
				"maskedNumber", c.getMaskedNumber(),
				"lastFour", c.getLastFour(),
				"network", c.getNetwork(),
				"cardholderName", c.getCardholderName(),
				"expiry", c.getExpiryDisplay(),
				"status", c.getStatus(),
				"onlineEnabled", c.isOnlinePurchases(),
				"internationalEnabled", c.isInternationalUse(),
				"atmEnabled", c.isAtmWithdrawals(),
				"contactlessEnabled", c.isContactless(),
				"dailySpendLimit", ApiViews.money(c.getDailySpendLimit()),
				"dailyAtmLimit", ApiViews.money(c.getDailyAtmLimit()));
	}

	record ControlsRequest(Boolean online, Boolean international, Boolean atm, Boolean contactless) {}

	record LimitsRequest(BigDecimal dailySpendLimit, BigDecimal dailyAtmLimit) {}
}
