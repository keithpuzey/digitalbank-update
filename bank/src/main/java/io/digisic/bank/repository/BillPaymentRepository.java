package io.digisic.bank.repository;

import java.util.List;

import org.springframework.data.repository.CrudRepository;

import io.digisic.bank.model.BillPayment;

public interface BillPaymentRepository extends CrudRepository<BillPayment, Long> {

	List<BillPayment> findTop20ByUsernameOrderByPaymentDateDescIdDesc(String username);

	long deleteByUsername(String username);
}
