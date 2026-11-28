package io.digisic.bank.model;

import java.math.BigDecimal;
import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;

/* Display exchange rate: how many units of the currency equal 1 USD. */
@Entity
@Table(name = "fx_rate")
public class FxRate {

	@Id
	@Column(name = "currency_code", length = 3, nullable = false)
	private String currencyCode;

	@Column(name = "units_per_usd", precision = 19, scale = 6, nullable = false)
	private BigDecimal unitsPerUsd;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "updated_at")
	private Date updatedAt;

	@Column(name = "updated_by", length = 128)
	private String updatedBy;

	public FxRate() {}

	public FxRate(String currencyCode, BigDecimal unitsPerUsd, String updatedBy) {
		this.currencyCode = currencyCode;
		this.unitsPerUsd = unitsPerUsd;
		this.updatedBy = updatedBy;
		this.updatedAt = new Date();
	}

	public String getCurrencyCode() { return currencyCode; }
	public BigDecimal getUnitsPerUsd() { return unitsPerUsd; }
	public Date getUpdatedAt() { return updatedAt; }
	public String getUpdatedBy() { return updatedBy; }

	public void update(BigDecimal unitsPerUsd, String updatedBy) {
		this.unitsPerUsd = unitsPerUsd;
		this.updatedBy = updatedBy;
		this.updatedAt = new Date();
	}
}
