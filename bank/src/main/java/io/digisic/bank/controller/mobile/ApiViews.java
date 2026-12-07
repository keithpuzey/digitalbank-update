package io.digisic.bank.controller.mobile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;
import io.digisic.bank.model.Notification;

/*
 * JSON shapes shared by the mobile API controllers. Plain maps keep the wire format
 * explicit and stop JPA entities (owners, lazy collections) leaking into responses.
 */
final class ApiViews {

	private ApiViews() {}

	static Map<String, Object> account(Account a) {
		if (a == null) return null;
		return map(
				"id", a.getId(),
				"name", a.getName(),
				"accountNumber", a.getAccountNumber(),
				"type", a.getAccountType() == null ? null : a.getAccountType().getName(),
				"category", a.getAccountType() == null ? null : a.getAccountType().getCategory(),
				"ownership", a.getOwnershipType() == null ? null : a.getOwnershipType().getName(),
				"balance", money(a.getCurrentBalance()));
	}

	static Map<String, Object> transaction(AccountTransaction t) {
		return map(
				"id", t.getId(),
				"transactionNumber", t.getTransactionNumber(),
				"description", t.getDescription(),
				"amount", money(t.getAmount()),
				"runningBalance", money(t.getRunningBalance()),
				"transactionDate", t.getTransactionDate(),
				"accountId", t.getAccount() == null ? null : t.getAccount().getId(),
				"accountName", t.getAccount() == null ? null : t.getAccount().getName(),
				"typeCode", t.getTransactionType() == null ? null : t.getTransactionType().getCode(),
				"categoryCode", t.getTransactionCategory() == null ? null : t.getTransactionCategory().getCode(),
				"categoryName", t.getTransactionCategory() == null ? null : t.getTransactionCategory().getName());
	}

	static Map<String, Object> notification(Notification n) {
		return map(
				"id", n.getId(),
				"type", n.getDisplayType().name(),
				"typeLabel", n.getDisplayType().getLabel(),
				"tone", n.getDisplayType().getTone(),
				"content", n.getContent(),
				"link", n.getLink(),
				"read", n.isRead(),
				"timestamp", n.getTimestamp());
	}

	static BigDecimal money(BigDecimal v) {
		return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
	}

	/* Services parse amounts from text (same rules as the web forms); null stays null so they report "required". */
	static String text(BigDecimal v) {
		return v == null ? null : v.toPlainString();
	}

	/* Insertion-ordered map from alternating keys and values; null values are kept. */
	static Map<String, Object> map(Object... keyValues) {
		Map<String, Object> m = new LinkedHashMap<>();
		for (int i = 0; i < keyValues.length; i += 2) {
			m.put((String) keyValues[i], keyValues[i + 1]);
		}
		return m;
	}
}
