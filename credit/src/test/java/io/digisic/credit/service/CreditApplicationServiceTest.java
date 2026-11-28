package io.digisic.credit.service;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.Date;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import io.digisic.credit.model.CreditApplication;
import io.digisic.credit.model.CreditApplicationHistory;
import io.digisic.credit.repository.CreditApplicationRepository;

@RunWith(MockitoJUnitRunner.class)
public class CreditApplicationServiceTest {

	@Mock
	private CreditApplicationRepository creditApplicationRepository;

	@InjectMocks
	private CreditApplicationService creditApplicationService;

	@Test
	public void returnsOnlyApplicationsForResolvedUserInRepositoryOrder() {
		CreditApplication application = new CreditApplication();
		application.setEmailAddress("customer@example.com");
		application.setApplicationStatus("Declined");
		application.setApplicationStatusDetails("Application declined.");
		Date applicationDate = new Date();
		application.setApplicationDate(applicationDate);

		when(creditApplicationRepository.findByEmailAddressOrderByApplicationDateDesc("customer@example.com"))
				.thenReturn(Collections.singletonList(application));

		java.util.List<CreditApplicationHistory> history =
				creditApplicationService.getCreditApplicationHistory("customer@example.com");

		assertEquals(1, history.size());
		assertEquals("Declined", history.get(0).getApplicationStatus());
		assertEquals("Application declined.", history.get(0).getApplicationStatusDetails());
		assertEquals(applicationDate, history.get(0).getApplicationDate());
		verify(creditApplicationRepository)
				.findByEmailAddressOrderByApplicationDateDesc("customer@example.com");
	}
}
