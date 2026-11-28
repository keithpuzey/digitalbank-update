package io.digisic.bank.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import io.digisic.bank.model.AccountTransaction;

/** Paged, filterable access to all transactions for the admin transaction monitor. */
public interface AdminTransactionRepository
		extends JpaRepository<AccountTransaction, Long>, JpaSpecificationExecutor<AccountTransaction> {
}
