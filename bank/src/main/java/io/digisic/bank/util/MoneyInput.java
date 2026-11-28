package io.digisic.bank.util;

import java.math.BigDecimal;

/*
 * Parses user-entered money amounts. Throws IllegalArgumentException with a
 * user-facing message when the value is not a positive amount with at most
 * two decimal places that does not exceed the given maximum.
 */
public final class MoneyInput {

	private MoneyInput() {}

	public static BigDecimal parse(String raw, String label, BigDecimal max) {
		if (raw == null || raw.isBlank()) {
			throw new IllegalArgumentException(label + " is required.");
		}
		BigDecimal value;
		try {
			value = new BigDecimal(raw.trim().replace(",", "").replace("$", ""));
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException(label + " must be a valid amount (e.g. 25.00).");
		}
		if (value.signum() <= 0) {
			throw new IllegalArgumentException(label + " must be greater than $0.00.");
		}
		if (value.stripTrailingZeros().scale() > 2) {
			throw new IllegalArgumentException(label + " can have at most 2 decimal places.");
		}
		if (value.compareTo(max) > 0) {
			throw new IllegalArgumentException(label + " cannot exceed $" + String.format("%,.2f", max) + ".");
		}
		return value.setScale(2);
	}
}
