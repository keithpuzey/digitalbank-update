package io.digisic.bank.model;

import java.math.BigDecimal;

/* Loan product catalogue entry (not persisted; rate comes from the matching AccountType). */
public class LoanProduct {

	private final String code;
	private final String name;
	private final String icon;
	private final String tagline;
	private final BigDecimal minAmount;
	private final BigDecimal maxAmount;
	private final int minTerm;
	private final int maxTerm;
	private final int defaultTerm;
	private final BigDecimal defaultAmount;
	private final double rate;

	public LoanProduct(String code, String name, String icon, String tagline, BigDecimal minAmount, BigDecimal maxAmount,
					   int minTerm, int maxTerm, BigDecimal defaultAmount, int defaultTerm, double rate) {
		this.code = code;
		this.name = name;
		this.icon = icon;
		this.tagline = tagline;
		this.minAmount = minAmount;
		this.maxAmount = maxAmount;
		this.minTerm = minTerm;
		this.maxTerm = maxTerm;
		this.defaultAmount = defaultAmount;
		this.defaultTerm = defaultTerm;
		this.rate = rate;
	}

	public String getCode() { return code; }
	public String getName() { return name; }
	public String getIcon() { return icon; }
	public String getTagline() { return tagline; }
	public BigDecimal getMinAmount() { return minAmount; }
	public BigDecimal getMaxAmount() { return maxAmount; }
	public int getMinTerm() { return minTerm; }
	public int getMaxTerm() { return maxTerm; }
	public BigDecimal getDefaultAmount() { return defaultAmount; }
	public int getDefaultTerm() { return defaultTerm; }
	public double getRate() { return rate; }
}
