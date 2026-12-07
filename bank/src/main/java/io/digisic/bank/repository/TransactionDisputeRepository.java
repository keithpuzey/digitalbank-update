package io.digisic.bank.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.CrudRepository;

import io.digisic.bank.model.TransactionDispute;

public interface TransactionDisputeRepository extends CrudRepository<TransactionDispute, Long> {

	List<TransactionDispute> findByUsernameOrderByCreatedDateDesc(String username);

	Optional<TransactionDispute> findByIdAndUsername(Long id, String username);

	boolean existsByTransactionIdAndStatusNot(Long transactionId, TransactionDispute.Status status);

	List<TransactionDispute> findByStatusOrderByCreatedDateAsc(TransactionDispute.Status status);

	List<TransactionDispute> findTop25ByStatusNotOrderByResolvedDateDesc(TransactionDispute.Status status);

	long countByStatus(TransactionDispute.Status status);

	long deleteByUsername(String username);
}
