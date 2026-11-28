package io.digisic.bank.model;

import java.math.BigDecimal;
import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;

/*
 * Debit card linked to a checking account. Only the last four digits of the
 * generated card number are stored - the full PAN is never persisted.
 */
@Entity
@Table(name = "debit_card", indexes = @Index(name = "idx_debit_card_username", columnList = "username"))
public class DebitCard {

	public static final String STATUS_ACTIVE    = "ACTIVE";
	public static final String STATUS_FROZEN    = "FROZEN";
	public static final String STATUS_REPLACED  = "REPLACED";
	public static final String STATUS_CANCELLED = "CANCELLED";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "username", nullable = false, length = 150)
	private String username;

	@Column(name = "account_id", nullable = false)
	private Long accountId;

	@Column(name = "last_four", nullable = false, length = 4)
	private String lastFour;

	@Column(name = "card_network", length = 20)
	private String network = "VISA";

	@Column(name = "exp_month")
	private int expiryMonth;

	@Column(name = "exp_year")
	private int expiryYear;

	@Column(name = "cardholder_name", length = 120)
	private String cardholderName;

	@Column(name = "card_status", nullable = false, length = 20)
	private String status = STATUS_ACTIVE;

	@Column(name = "online_purchases")
	private boolean onlinePurchases = true;

	@Column(name = "international_use")
	private boolean internationalUse = false;

	@Column(name = "atm_withdrawals")
	private boolean atmWithdrawals = true;

	@Column(name = "contactless_enabled")
	private boolean contactless = true;

	@Column(name = "daily_spend_limit", precision = 12, scale = 2)
	private BigDecimal dailySpendLimit;

	@Column(name = "daily_atm_limit", precision = 12, scale = 2)
	private BigDecimal dailyAtmLimit;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "created_date")
	private Date createdDate;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "status_changed_date")
	private Date statusChangedDate;

	public DebitCard() {}

	public String getMaskedNumber() {
		return "\u2022\u2022\u2022\u2022 " + lastFour;
	}

	public String getExpiryDisplay() {
		return String.format("%02d/%02d", expiryMonth, expiryYear % 100);
	}

	public boolean isActive() { return STATUS_ACTIVE.equals(status); }
	public boolean isFrozen() { return STATUS_FROZEN.equals(status); }
	public boolean isLive() { return isActive() || isFrozen(); }

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public String getUsername() { return username; }
	public void setUsername(String username) { this.username = username; }
	public Long getAccountId() { return accountId; }
	public void setAccountId(Long accountId) { this.accountId = accountId; }
	public String getLastFour() { return lastFour; }
	public void setLastFour(String lastFour) { this.lastFour = lastFour; }
	public String getNetwork() { return network; }
	public void setNetwork(String network) { this.network = network; }
	public int getExpiryMonth() { return expiryMonth; }
	public void setExpiryMonth(int expiryMonth) { this.expiryMonth = expiryMonth; }
	public int getExpiryYear() { return expiryYear; }
	public void setExpiryYear(int expiryYear) { this.expiryYear = expiryYear; }
	public String getCardholderName() { return cardholderName; }
	public void setCardholderName(String cardholderName) { this.cardholderName = cardholderName; }
	public String getStatus() { return status; }
	public void setStatus(String status) { this.status = status; }
	public boolean isOnlinePurchases() { return onlinePurchases; }
	public void setOnlinePurchases(boolean onlinePurchases) { this.onlinePurchases = onlinePurchases; }
	public boolean isInternationalUse() { return internationalUse; }
	public void setInternationalUse(boolean internationalUse) { this.internationalUse = internationalUse; }
	public boolean isAtmWithdrawals() { return atmWithdrawals; }
	public void setAtmWithdrawals(boolean atmWithdrawals) { this.atmWithdrawals = atmWithdrawals; }
	public boolean isContactless() { return contactless; }
	public void setContactless(boolean contactless) { this.contactless = contactless; }
	public BigDecimal getDailySpendLimit() { return dailySpendLimit; }
	public void setDailySpendLimit(BigDecimal dailySpendLimit) { this.dailySpendLimit = dailySpendLimit; }
	public BigDecimal getDailyAtmLimit() { return dailyAtmLimit; }
	public void setDailyAtmLimit(BigDecimal dailyAtmLimit) { this.dailyAtmLimit = dailyAtmLimit; }
	public Date getCreatedDate() { return createdDate; }
	public void setCreatedDate(Date createdDate) { this.createdDate = createdDate; }
	public Date getStatusChangedDate() { return statusChangedDate; }
	public void setStatusChangedDate(Date statusChangedDate) { this.statusChangedDate = statusChangedDate; }
}
