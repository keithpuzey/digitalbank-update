package io.digisic.bank.model;

import java.math.BigDecimal;
import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;

/*
 * A customer's dispute of a debit transaction. Transaction details are copied when the
 * dispute is filed (no FKs) so disputes survive account or transaction deletion.
 */
@Entity
@Table(name = "transaction_dispute")
public class TransactionDispute {

	public enum Reason {
		UNAUTHORIZED("I didn't make this transaction"),
		DUPLICATE("Duplicate charge"),
		NOT_RECEIVED("Goods or services not received"),
		INCORRECT_AMOUNT("Charged the wrong amount"),
		CANCELLED("Charged after I cancelled"),
		OTHER("Other");

		private final String label;
		Reason(String label) { this.label = label; }
		public String getLabel() { return label; }
	}

	public enum Status {
		SUBMITTED("Submitted", "warning"),
		REFUNDED("Refunded", "success"),
		REJECTED("Rejected", "danger"),
		WITHDRAWN("Withdrawn", "");

		private final String label;
		private final String pill;
		Status(String label, String pill) { this.label = label; this.pill = pill; }
		public String getLabel() { return label; }
		public String getPill() { return pill; }
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@Column(name = "username", nullable = false)
	private String username;

	@Column(name = "account_id", nullable = false)
	private Long accountId;

	@Column(name = "account_name", length = 60)
	private String accountName;

	@Column(name = "transaction_id", nullable = false)
	private Long transactionId;

	@Column(name = "transaction_number")
	private Long transactionNumber;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "transaction_date")
	private Date transactionDate;

	@Column(name = "transaction_description", length = 255)
	private String transactionDescription;

	@Column(name = "category_code", length = 8)
	private String categoryCode;

	/* Disputed amount as a positive number. */
	@Column(name = "amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(name = "reason", nullable = false, length = 24)
	private Reason reason;

	@Column(name = "details", length = 500)
	private String details;

	@Enumerated(EnumType.STRING)
	@Column(name = "dispute_status", nullable = false, length = 16)
	private Status status = Status.SUBMITTED;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "created_date", nullable = false)
	private Date createdDate;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "resolved_date")
	private Date resolvedDate;

	@Column(name = "resolved_by")
	private String resolvedBy;

	@Column(name = "resolution_note", length = 300)
	private String resolutionNote;

	@Column(name = "refund_transaction_number")
	private Long refundTransactionNumber;

	public Long getId() { return id; }
	public String getUsername() { return username; }
	public void setUsername(String username) { this.username = username; }
	public Long getAccountId() { return accountId; }
	public void setAccountId(Long accountId) { this.accountId = accountId; }
	public String getAccountName() { return accountName; }
	public void setAccountName(String accountName) { this.accountName = accountName; }
	public Long getTransactionId() { return transactionId; }
	public void setTransactionId(Long transactionId) { this.transactionId = transactionId; }
	public Long getTransactionNumber() { return transactionNumber; }
	public void setTransactionNumber(Long transactionNumber) { this.transactionNumber = transactionNumber; }
	public Date getTransactionDate() { return transactionDate; }
	public void setTransactionDate(Date transactionDate) { this.transactionDate = transactionDate; }
	public String getTransactionDescription() { return transactionDescription; }
	public void setTransactionDescription(String transactionDescription) { this.transactionDescription = transactionDescription; }
	public String getCategoryCode() { return categoryCode; }
	public void setCategoryCode(String categoryCode) { this.categoryCode = categoryCode; }
	public BigDecimal getAmount() { return amount; }
	public void setAmount(BigDecimal amount) { this.amount = amount; }
	public Reason getReason() { return reason; }
	public void setReason(Reason reason) { this.reason = reason; }
	public String getDetails() { return details; }
	public void setDetails(String details) { this.details = details; }
	public Status getStatus() { return status; }
	public void setStatus(Status status) { this.status = status; }
	public Date getCreatedDate() { return createdDate; }
	public void setCreatedDate(Date createdDate) { this.createdDate = createdDate; }
	public Date getResolvedDate() { return resolvedDate; }
	public void setResolvedDate(Date resolvedDate) { this.resolvedDate = resolvedDate; }
	public String getResolvedBy() { return resolvedBy; }
	public void setResolvedBy(String resolvedBy) { this.resolvedBy = resolvedBy; }
	public String getResolutionNote() { return resolutionNote; }
	public void setResolutionNote(String resolutionNote) { this.resolutionNote = resolutionNote; }
	public Long getRefundTransactionNumber() { return refundTransactionNumber; }
	public void setRefundTransactionNumber(Long refundTransactionNumber) { this.refundTransactionNumber = refundTransactionNumber; }
	public boolean isOpen() { return status == Status.SUBMITTED; }
}
