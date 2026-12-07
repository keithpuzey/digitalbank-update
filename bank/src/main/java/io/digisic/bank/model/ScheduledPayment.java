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
 * A one-time or recurring Bill Pay payment from a checking account to a payee.
 * Keyed by username / ids (no FKs) so it never blocks user or account deletion.
 */
@Entity
@Table(name = "scheduled_payment")
public class ScheduledPayment {

	public enum Status { ACTIVE, COMPLETED, FAILED, CANCELLED }

	public enum Frequency {
		ONCE("One time", 0),
		WEEKLY("Weekly", 52),
		BIWEEKLY("Every 2 weeks", 26),
		MONTHLY("Monthly", 12);

		private final String label;
		private final int perYear;

		Frequency(String label, int perYear) {
			this.label = label;
			this.perYear = perYear;
		}

		public String getLabel() { return label; }
		public int getPerYear() { return perYear; }

		/*
		 * Next payment date after {@code date}. Monthly payments keep their original day of the
		 * month (anchorDay) and fall back to the last day of shorter months, so a payment on the
		 * 31st runs on Feb 28 and then on Mar 31 again. Returns null for one-time payments.
		 */
		public LocalDate next(LocalDate date, int anchorDay) {
			switch (this) {
				case WEEKLY: return date.plusWeeks(1);
				case BIWEEKLY: return date.plusWeeks(2);
				case MONTHLY:
					LocalDate m = date.plusMonths(1);
					return m.withDayOfMonth(Math.min(anchorDay, m.lengthOfMonth()));
				default: return null;
			}
		}
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@Column(name = "username", nullable = false)
	private String username;

	@Column(name = "payee_id", nullable = false)
	private Long payeeId;

	@Column(name = "from_account_id", nullable = false)
	private Long fromAccountId;

	@Column(name = "amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	@Column(name = "frequency", nullable = false, length = 16)
	private Frequency frequency;

	@Column(name = "anchor_day", nullable = false)
	private int anchorDay;

	@Column(name = "next_payment_date")
	private LocalDate nextPaymentDate;

	@Column(name = "last_payment_date")
	private LocalDate lastPaymentDate;

	@Column(name = "payments_made", nullable = false)
	private int paymentsMade;

	@Column(name = "memo", length = 60)
	private String memo;

	@Enumerated(EnumType.STRING)
	@Column(name = "payment_status", nullable = false, length = 16)
	private Status status = Status.ACTIVE;

	@Column(name = "last_result", length = 160)
	private String lastResult;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "created_date", nullable = false)
	private Date createdDate;

	public Long getId() { return id; }
	public String getUsername() { return username; }
	public void setUsername(String username) { this.username = username; }
	public Long getPayeeId() { return payeeId; }
	public void setPayeeId(Long payeeId) { this.payeeId = payeeId; }
	public Long getFromAccountId() { return fromAccountId; }
	public void setFromAccountId(Long fromAccountId) { this.fromAccountId = fromAccountId; }
	public BigDecimal getAmount() { return amount; }
	public void setAmount(BigDecimal amount) { this.amount = amount; }
	public Frequency getFrequency() { return frequency; }
	public void setFrequency(Frequency frequency) { this.frequency = frequency; }
	public int getAnchorDay() { return anchorDay; }
	public void setAnchorDay(int anchorDay) { this.anchorDay = anchorDay; }
	public LocalDate getNextPaymentDate() { return nextPaymentDate; }
	public void setNextPaymentDate(LocalDate nextPaymentDate) { this.nextPaymentDate = nextPaymentDate; }
	public LocalDate getLastPaymentDate() { return lastPaymentDate; }
	public void setLastPaymentDate(LocalDate lastPaymentDate) { this.lastPaymentDate = lastPaymentDate; }
	public int getPaymentsMade() { return paymentsMade; }
	public void setPaymentsMade(int paymentsMade) { this.paymentsMade = paymentsMade; }
	public String getMemo() { return memo; }
	public void setMemo(String memo) { this.memo = memo; }
	public Status getStatus() { return status; }
	public void setStatus(Status status) { this.status = status; }
	public String getLastResult() { return lastResult; }
	public void setLastResult(String lastResult) { this.lastResult = lastResult; }
	public Date getCreatedDate() { return createdDate; }
	public void setCreatedDate(Date createdDate) { this.createdDate = createdDate; }
	public boolean isActive() { return status == Status.ACTIVE; }
}
