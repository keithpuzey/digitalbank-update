package io.digisic.bank.model;

import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;

/*
 * A company or person the user pays through Bill Pay. Keyed by username (no FK to users).
 */
@Entity
@Table(name = "bill_payee")
public class Payee {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@Column(name = "username", nullable = false)
	private String username;

	@Column(name = "payee_name", nullable = false, length = 60)
	private String name;

	/* The user's account number / reference with the biller. */
	@Column(name = "account_reference", nullable = false, length = 30)
	private String accountReference;

	@Column(name = "category_code", nullable = false, length = 8)
	private String categoryCode;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "created_date", nullable = false)
	private Date createdDate;

	public Long getId() { return id; }
	public String getUsername() { return username; }
	public void setUsername(String username) { this.username = username; }
	public String getName() { return name; }
	public void setName(String name) { this.name = name; }
	public String getAccountReference() { return accountReference; }
	public void setAccountReference(String accountReference) { this.accountReference = accountReference; }
	public String getCategoryCode() { return categoryCode; }
	public void setCategoryCode(String categoryCode) { this.categoryCode = categoryCode; }
	public Date getCreatedDate() { return createdDate; }
	public void setCreatedDate(Date createdDate) { this.createdDate = createdDate; }

	/* Last four characters of the reference, e.g. "…0044". */
	public String getMaskedReference() {
		String ref = accountReference == null ? "" : accountReference;
		return ref.length() <= 4 ? ref : "…" + ref.substring(ref.length() - 4);
	}
}
