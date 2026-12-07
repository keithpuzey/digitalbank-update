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
 * History of each Bill Pay attempt (successful or failed). Payee name is copied so the
 * history stays readable after a payee is deleted.
 */
@Entity
@Table(name = "bill_payment")
public class BillPayment {

	public enum Status { PAID, FAILED }

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@Column(name = "username", nullable = false)
	private String username;

	@Column(name = "scheduled_payment_id")
	private Long scheduledPaymentId;

	@Column(name = "payee_name", nullable = false, length = 60)
	private String payeeName;

	@Column(name = "from_account_id")
	private Long fromAccountId;

	@Column(name = "amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal amount;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "payment_date", nullable = false)
	private Date paymentDate;

	@Enumerated(EnumType.STRING)
	@Column(name = "payment_status", nullable = false, length = 16)
	private Status status;

	@Column(name = "message", length = 160)
	private String message;

	@Column(name = "transaction_number")
	private Long transactionNumber;

	public Long getId() { return id; }
	public String getUsername() { return username; }
	public void setUsername(String username) { this.username = username; }
	public Long getScheduledPaymentId() { return scheduledPaymentId; }
	public void setScheduledPaymentId(Long scheduledPaymentId) { this.scheduledPaymentId = scheduledPaymentId; }
	public String getPayeeName() { return payeeName; }
	public void setPayeeName(String payeeName) { this.payeeName = payeeName; }
	public Long getFromAccountId() { return fromAccountId; }
	public void setFromAccountId(Long fromAccountId) { this.fromAccountId = fromAccountId; }
	public BigDecimal getAmount() { return amount; }
	public void setAmount(BigDecimal amount) { this.amount = amount; }
	public Date getPaymentDate() { return paymentDate; }
	public void setPaymentDate(Date paymentDate) { this.paymentDate = paymentDate; }
	public Status getStatus() { return status; }
	public void setStatus(Status status) { this.status = status; }
	public String getMessage() { return message; }
	public void setMessage(String message) { this.message = message; }
	public Long getTransactionNumber() { return transactionNumber; }
	public void setTransactionNumber(Long transactionNumber) { this.transactionNumber = transactionNumber; }
	public boolean isPaid() { return status == Status.PAID; }
}
