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

@Entity
@Table(name = "loan_application", indexes = {
		@Index(name = "idx_loan_app_username", columnList = "username"),
		@Index(name = "idx_loan_app_status", columnList = "app_status") })
public class LoanApplication {

	public static final String STATUS_SUBMITTED      = "SUBMITTED";
	public static final String STATUS_APPROVED       = "APPROVED";
	public static final String STATUS_DECLINED       = "DECLINED";
	public static final String STATUS_PENDING_REVIEW = "PENDING_REVIEW";
	public static final String STATUS_FUNDED         = "FUNDED";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "username", nullable = false, length = 150)
	private String username;

	@Column(name = "loan_type_code", nullable = false, length = 3)
	private String loanTypeCode;

	@Column(name = "amount_requested", precision = 14, scale = 2)
	private BigDecimal amountRequested;

	@Column(name = "term_months")
	private int termMonths;

	@Column(name = "loan_purpose", length = 200)
	private String purpose;

	@Column(name = "annual_income", precision = 14, scale = 2)
	private BigDecimal annualIncome;

	@Column(name = "monthly_debts", precision = 14, scale = 2)
	private BigDecimal monthlyDebts;

	@Column(name = "employment_status", length = 30)
	private String employmentStatus;

	@Column(name = "disbursement_account_id")
	private Long disbursementAccountId;

	@Column(name = "app_status", nullable = false, length = 20)
	private String status = STATUS_SUBMITTED;

	@Column(name = "decision_reason", length = 500)
	private String decisionReason;

	@Column(name = "interest_rate")
	private double rate;

	@Column(name = "monthly_payment", precision = 14, scale = 2)
	private BigDecimal monthlyPayment;

	@Column(name = "dti_ratio")
	private double dti;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "created_date")
	private Date createdDate;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "decided_date")
	private Date decidedDate;

	@Column(name = "decided_by", length = 150)
	private String decidedBy;

	@Column(name = "loan_account_id")
	private Long loanAccountId;

	public LoanApplication() {}

	public BigDecimal getTotalInterest() {
		if (monthlyPayment == null || amountRequested == null) return BigDecimal.ZERO;
		return monthlyPayment.multiply(BigDecimal.valueOf(termMonths)).subtract(amountRequested).max(BigDecimal.ZERO);
	}

	public String getStatusLabel() {
		switch (status) {
			case STATUS_PENDING_REVIEW: return "Pending review";
			case STATUS_FUNDED: return "Approved & funded";
			case STATUS_APPROVED: return "Approved";
			case STATUS_DECLINED: return "Declined";
			default: return "Submitted";
		}
	}

	public String getStatusPill() {
		switch (status) {
			case STATUS_PENDING_REVIEW: return "warning";
			case STATUS_FUNDED: case STATUS_APPROVED: return "success";
			case STATUS_DECLINED: return "danger";
			default: return "info";
		}
	}

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public String getUsername() { return username; }
	public void setUsername(String username) { this.username = username; }
	public String getLoanTypeCode() { return loanTypeCode; }
	public void setLoanTypeCode(String loanTypeCode) { this.loanTypeCode = loanTypeCode; }
	public BigDecimal getAmountRequested() { return amountRequested; }
	public void setAmountRequested(BigDecimal amountRequested) { this.amountRequested = amountRequested; }
	public int getTermMonths() { return termMonths; }
	public void setTermMonths(int termMonths) { this.termMonths = termMonths; }
	public String getPurpose() { return purpose; }
	public void setPurpose(String purpose) { this.purpose = purpose; }
	public BigDecimal getAnnualIncome() { return annualIncome; }
	public void setAnnualIncome(BigDecimal annualIncome) { this.annualIncome = annualIncome; }
	public BigDecimal getMonthlyDebts() { return monthlyDebts; }
	public void setMonthlyDebts(BigDecimal monthlyDebts) { this.monthlyDebts = monthlyDebts; }
	public String getEmploymentStatus() { return employmentStatus; }
	public void setEmploymentStatus(String employmentStatus) { this.employmentStatus = employmentStatus; }
	public Long getDisbursementAccountId() { return disbursementAccountId; }
	public void setDisbursementAccountId(Long disbursementAccountId) { this.disbursementAccountId = disbursementAccountId; }
	public String getStatus() { return status; }
	public void setStatus(String status) { this.status = status; }
	public String getDecisionReason() { return decisionReason; }
	public void setDecisionReason(String decisionReason) { this.decisionReason = decisionReason; }
	public double getRate() { return rate; }
	public void setRate(double rate) { this.rate = rate; }
	public BigDecimal getMonthlyPayment() { return monthlyPayment; }
	public void setMonthlyPayment(BigDecimal monthlyPayment) { this.monthlyPayment = monthlyPayment; }
	public double getDti() { return dti; }
	public void setDti(double dti) { this.dti = dti; }
	public Date getCreatedDate() { return createdDate; }
	public void setCreatedDate(Date createdDate) { this.createdDate = createdDate; }
	public Date getDecidedDate() { return decidedDate; }
	public void setDecidedDate(Date decidedDate) { this.decidedDate = decidedDate; }
	public String getDecidedBy() { return decidedBy; }
	public void setDecidedBy(String decidedBy) { this.decidedBy = decidedBy; }
	public Long getLoanAccountId() { return loanAccountId; }
	public void setLoanAccountId(Long loanAccountId) { this.loanAccountId = loanAccountId; }
}
