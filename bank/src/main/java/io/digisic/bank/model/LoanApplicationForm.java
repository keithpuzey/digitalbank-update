package io.digisic.bank.model;

/* Raw, unvalidated loan application input bound from the apply form. */
public class LoanApplicationForm {

	private String loanType = "PLN";
	private String amount;
	private String termMonths;
	private String purpose;
	private String annualIncome;
	private String monthlyDebts;
	private String employmentStatus;
	private String disbursementAccountId;

	public String getLoanType() { return loanType; }
	public void setLoanType(String loanType) { this.loanType = loanType; }
	public String getAmount() { return amount; }
	public void setAmount(String amount) { this.amount = amount; }
	public String getTermMonths() { return termMonths; }
	public void setTermMonths(String termMonths) { this.termMonths = termMonths; }
	public String getPurpose() { return purpose; }
	public void setPurpose(String purpose) { this.purpose = purpose; }
	public String getAnnualIncome() { return annualIncome; }
	public void setAnnualIncome(String annualIncome) { this.annualIncome = annualIncome; }
	public String getMonthlyDebts() { return monthlyDebts; }
	public void setMonthlyDebts(String monthlyDebts) { this.monthlyDebts = monthlyDebts; }
	public String getEmploymentStatus() { return employmentStatus; }
	public void setEmploymentStatus(String employmentStatus) { this.employmentStatus = employmentStatus; }
	public String getDisbursementAccountId() { return disbursementAccountId; }
	public void setDisbursementAccountId(String disbursementAccountId) { this.disbursementAccountId = disbursementAccountId; }
}
