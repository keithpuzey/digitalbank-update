package io.digisic.bank.repository;

import java.util.Collection;
import java.util.Date;
import java.util.List;

import org.springframework.data.repository.Repository;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.AccountTransaction;

/*
 * Read-only transaction queries used by spending insights / budgets.
 */
public interface InsightsTransactionRepository extends Repository<AccountTransaction, Long> {

	List<AccountTransaction> findByAccountInAndTransactionDateGreaterThanEqualAndTransactionDateLessThan(
			Collection<Account> accounts, Date from, Date to);
}
