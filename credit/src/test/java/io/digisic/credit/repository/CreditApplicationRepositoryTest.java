package io.digisic.credit.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import javax.validation.Validation;
import javax.validation.Validator;
import javax.validation.ValidatorFactory;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit4.SpringRunner;

import io.digisic.credit.model.CreditApplication;
import io.digisic.credit.model.Account;

@RunWith(SpringRunner.class)
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
public class CreditApplicationRepositoryTest {

	@Autowired
	private CreditApplicationRepository repository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private TestEntityManager entityManager;

	@Test
	public void historyReturnsOnlyMatchingApplicationsNewestFirst() {
		String insert = "insert into credit_application (id, email_address, application_date, application_status, "
				+ "agree_terms, balance_transfer, cash_advance, dob) values (?, ?, ?, ?, true, false, false, '1990-01-01')";
		jdbcTemplate.update(insert,
				1L, "user@example.com", java.sql.Timestamp.valueOf("2026-01-01 10:00:00"), "Declined");
		jdbcTemplate.update(insert,
				2L, "other@example.com", java.sql.Timestamp.valueOf("2026-01-03 10:00:00"), "Approved");
		jdbcTemplate.update(insert,
				3L, "user@example.com", java.sql.Timestamp.valueOf("2026-01-02 10:00:00"), "Approved");

		List<CreditApplication> history = repository.findByEmailAddressOrderByApplicationDateDesc("user@example.com");

		assertEquals(2, history.size());
		assertEquals("Approved", history.get(0).getApplicationStatus());
		assertEquals("Declined", history.get(1).getApplicationStatus());
		assertTrue(repository.findByEmailAddressOrderByApplicationDateDesc("missing@example.com").isEmpty());
	}

	@Test
	public void validationRecognizesApplicationConstraints() {
		try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
			Validator validator = factory.getValidator();
			CreditApplication application = new CreditApplication();
			assertEquals(1, validator.validateProperty(application, "emailAddress").size());
			application.setEmailAddress("user@example.com");
			assertTrue(validator.validateProperty(application, "emailAddress").isEmpty());
		}
	}

	@Test
	public void persistsGeneratedAccountNumber() {
		Account account = new Account();
		entityManager.persistAndFlush(account);
		Long number = account.getAccountNumber();
		assertTrue(number != null);
		Long id = account.getId();
		entityManager.clear();
		assertEquals(number, entityManager.find(Account.class, id).getAccountNumber());
	}
}
