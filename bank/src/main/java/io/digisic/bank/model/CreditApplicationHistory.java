package io.digisic.bank.model;

import java.util.Date;

import com.fasterxml.jackson.annotation.JsonFormat;

public class CreditApplicationHistory {

	private Long applicationNumber;

	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
	private Date applicationDate;

	private String applicationStatus;
	private String applicationStatusDetails;

	public Long getApplicationNumber() {
		return applicationNumber;
	}

	public void setApplicationNumber(Long applicationNumber) {
		this.applicationNumber = applicationNumber;
	}

	public Date getApplicationDate() {
		return applicationDate;
	}

	public void setApplicationDate(Date applicationDate) {
		this.applicationDate = applicationDate;
	}

	public String getApplicationStatus() {
		return applicationStatus;
	}

	public void setApplicationStatus(String applicationStatus) {
		this.applicationStatus = applicationStatus;
	}

	public String getApplicationStatusDetails() {
		return applicationStatusDetails;
	}

	public void setApplicationStatusDetails(String applicationStatusDetails) {
		this.applicationStatusDetails = applicationStatusDetails;
	}
}
