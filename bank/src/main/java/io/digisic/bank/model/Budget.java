package io.digisic.bank.model;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/*
 * Monthly spending limit for one transaction category. One per user per category.
 * Keyed by username (no FK to users).
 */
@Entity
@Table(name = "user_budget",
       uniqueConstraints = @UniqueConstraint(columnNames = {"username", "category_code"}))
public class Budget {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@Column(name = "username", nullable = false)
	private String username;

	@Column(name = "category_code", nullable = false, length = 8)
	private String categoryCode;

	@Column(name = "monthly_limit", nullable = false, precision = 12, scale = 2)
	private BigDecimal monthlyLimit;

	public Budget() {}

	public Budget(String username, String categoryCode, BigDecimal monthlyLimit) {
		this.username = username;
		this.categoryCode = categoryCode;
		this.monthlyLimit = monthlyLimit;
	}

	public Long getId() { return id; }
	public String getUsername() { return username; }
	public String getCategoryCode() { return categoryCode; }
	public BigDecimal getMonthlyLimit() { return monthlyLimit; }
	public void setMonthlyLimit(BigDecimal monthlyLimit) { this.monthlyLimit = monthlyLimit; }
}
