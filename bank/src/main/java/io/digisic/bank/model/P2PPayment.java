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
 * A person-to-person payment between two bank customers. Users and accounts are
 * referenced by username / id only (no FK relationships) so the record never
 * blocks user or account deletion.
 */
@Entity
@Table(name = "p2p_payment", indexes = {
		@Index(name = "idx_p2p_sender", columnList = "sender_username"),
		@Index(name = "idx_p2p_recipient", columnList = "recipient_username") })
public class P2PPayment {

	public static final String STATUS_COMPLETED = "COMPLETED";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@Column(name = "reference_no", nullable = false, unique = true, length = 32)
	private String reference;

	@Column(name = "sender_username", nullable = false)
	private String senderUsername;

	@Column(name = "sender_display", length = 80)
	private String senderDisplay;

	@Column(name = "recipient_username", nullable = false)
	private String recipientUsername;

	@Column(name = "recipient_display", length = 80)
	private String recipientDisplay;

	@Column(name = "amount", nullable = false, precision = 19, scale = 2)
	private BigDecimal amount;

	@Column(name = "memo", length = 140)
	private String memo;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "created_at", nullable = false)
	private Date createdAt;

	@Column(name = "from_account_id")
	private Long fromAccountId;

	@Column(name = "to_account_id")
	private Long toAccountId;

	@Column(name = "payment_status", length = 20)
	private String status;

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public String getReference() { return reference; }
	public void setReference(String reference) { this.reference = reference; }
	public String getSenderUsername() { return senderUsername; }
	public void setSenderUsername(String senderUsername) { this.senderUsername = senderUsername; }
	public String getSenderDisplay() { return senderDisplay; }
	public void setSenderDisplay(String senderDisplay) { this.senderDisplay = senderDisplay; }
	public String getRecipientUsername() { return recipientUsername; }
	public void setRecipientUsername(String recipientUsername) { this.recipientUsername = recipientUsername; }
	public String getRecipientDisplay() { return recipientDisplay; }
	public void setRecipientDisplay(String recipientDisplay) { this.recipientDisplay = recipientDisplay; }
	public BigDecimal getAmount() { return amount; }
	public void setAmount(BigDecimal amount) { this.amount = amount; }
	public String getMemo() { return memo; }
	public void setMemo(String memo) { this.memo = memo; }
	public Date getCreatedAt() { return createdAt; }
	public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
	public Long getFromAccountId() { return fromAccountId; }
	public void setFromAccountId(Long fromAccountId) { this.fromAccountId = fromAccountId; }
	public Long getToAccountId() { return toAccountId; }
	public void setToAccountId(Long toAccountId) { this.toAccountId = toAccountId; }
	public String getStatus() { return status; }
	public void setStatus(String status) { this.status = status; }
}
