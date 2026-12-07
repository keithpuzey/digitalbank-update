package io.digisic.bank.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

import io.digisic.bank.model.AccountTransaction;

public final class TransactionOrder {

	private TransactionOrder() {}

	/* Newest first (date, then transaction number), so new activity is listed first. Returns a copy. */
	public static List<AccountTransaction> newestFirst(List<AccountTransaction> transactions) {
		List<AccountTransaction> sorted = new ArrayList<>(transactions == null ? List.of() : transactions);
		sorted.sort(Comparator.comparing(AccountTransaction::getTransactionDate,
						Comparator.nullsLast(Comparator.<Date>reverseOrder()))
				.thenComparing(AccountTransaction::getTransactionNumber,
						Comparator.nullsLast(Comparator.<Long>reverseOrder())));
		return sorted;
	}
}
