package io.digisic.credit.model;

import java.util.Date;

import com.fasterxml.jackson.annotation.JsonFormat;

public class CreditApplicationHistory {

	private Long applicationNumber;

	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX")
	private Date applicationDate;

	private String applicationStatus;
	private String applicationStatusDetails;

	public CreditApplicationHistory(CreditApplication application) {
		this.applicationNumber = application.getApplicationNumber();
		this.applicationDate = application.getApplicationDate();
		this.applicationStatus = application.getApplicationStatus();
		this.applicationStatusDetails = application.getApplicationStatusDetails();
	}

	public Long getApplicationNumber() {
		return applicationNumber;
	}

	public Date getApplicationDate() {
		return applicationDate;
	}

	public String getApplicationStatus() {
		return applicationStatus;
	}

	public String getApplicationStatusDetails() {
		return applicationStatusDetails;
	}
}
