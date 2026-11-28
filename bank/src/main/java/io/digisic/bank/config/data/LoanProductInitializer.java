package io.digisic.bank.config.data;

import java.math.BigDecimal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import io.digisic.bank.model.AccountType;
import io.digisic.bank.repository.AccountTypeRepository;
import io.digisic.bank.service.LoanService;

/* Idempotently adds the Personal Loan account type (runs after DefaultData has seeded the core types). */
@Component
public class LoanProductInitializer {

	private static final Logger LOG = LoggerFactory.getLogger(LoanProductInitializer.class);

	@Autowired
	private AccountTypeRepository accountTypeRepository;

	@EventListener(ApplicationReadyEvent.class)
	public void ensurePersonalLoanType() {
		if (accountTypeRepository.findByCode(LoanService.PERSONAL) == null) {
			accountTypeRepository.save(new AccountType(LoanService.PERSONAL, LoanService.LOAN_CATEGORY, "Personal Loan",
					LoanService.PERSONAL_DEFAULT_RATE, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
			LOG.info("** Added Personal Loan (PLN) account type");
		}
	}
}
