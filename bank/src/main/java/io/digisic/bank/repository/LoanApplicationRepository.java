package io.digisic.bank.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.LoanApplication;

@Repository
public interface LoanApplicationRepository extends JpaRepository<LoanApplication, Long> {

	List<LoanApplication> findByUsernameOrderByCreatedDateDesc(String username);

	List<LoanApplication> findByStatusOrderByCreatedDateAsc(String status);

	List<LoanApplication> findTop25ByStatusInOrderByDecidedDateDesc(Collection<String> statuses);

	@Transactional
	long deleteByUsername(String username);
}
