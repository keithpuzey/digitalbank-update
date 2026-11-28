package io.digisic.bank.model;

import java.math.BigDecimal;
import java.time.LocalDate;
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
 * A user's savings goal. Keyed by username and the linked savings account id
 * (no FKs to users/account) so goals never block user or account deletion.
 */
@Entity
@Table(name = "savings_goal")
public class SavingsGoal {

	public enum Status { ACTIVE, COMPLETED }

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@Column(name = "username", nullable = false)
	private String username;

	@Column(name = "goal_name", nullable = false, length = 40)
	private String name;

	@Column(name = "icon", nullable = false, length = 32)
	private String icon;

	@Column(name = "target_amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal targetAmount;

	@Column(name = "target_date")
	private LocalDate targetDate;

	@Column(name = "savings_account_id", nullable = false)
	private Long accountId;

	@Column(name = "saved_amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal savedAmount = BigDecimal.ZERO;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "created_date", nullable = false)
	private Date createdDate;

	@Enumerated(EnumType.STRING)
	@Column(name = "goal_status", nullable = false, length = 16)
	private Status status = Status.ACTIVE;

	public Long getId() { return id; }
	public String getUsername() { return username; }
	public void setUsername(String username) { this.username = username; }
	public String getName() { return name; }
	public void setName(String name) { this.name = name; }
	public String getIcon() { return icon; }
	public void setIcon(String icon) { this.icon = icon; }
	public BigDecimal getTargetAmount() { return targetAmount; }
	public void setTargetAmount(BigDecimal targetAmount) { this.targetAmount = targetAmount; }
	public LocalDate getTargetDate() { return targetDate; }
	public void setTargetDate(LocalDate targetDate) { this.targetDate = targetDate; }
	public Long getAccountId() { return accountId; }
	public void setAccountId(Long accountId) { this.accountId = accountId; }
	public BigDecimal getSavedAmount() { return savedAmount; }
	public void setSavedAmount(BigDecimal savedAmount) { this.savedAmount = savedAmount; }
	public Date getCreatedDate() { return createdDate; }
	public void setCreatedDate(Date createdDate) { this.createdDate = createdDate; }
	public Status getStatus() { return status; }
	public void setStatus(Status status) { this.status = status; }
	public boolean isCompleted() { return status == Status.COMPLETED; }
}
