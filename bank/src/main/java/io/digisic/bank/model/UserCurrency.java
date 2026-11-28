package io.digisic.bank.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/* A user's preferred display currency. Keyed by username, no FK to users. */
@Entity
@Table(name = "user_currency")
public class UserCurrency {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@Column(name = "username", nullable = false, unique = true)
	private String username;

	@Column(name = "currency_code", length = 3, nullable = false)
	private String currencyCode;

	public UserCurrency() {}

	public UserCurrency(String username, String currencyCode) {
		this.username = username;
		this.currencyCode = currencyCode;
	}

	public String getUsername() { return username; }
	public String getCurrencyCode() { return currencyCode; }
	public void setCurrencyCode(String currencyCode) { this.currencyCode = currencyCode; }
}
