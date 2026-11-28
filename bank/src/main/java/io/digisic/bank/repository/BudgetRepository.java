package io.digisic.bank.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.CrudRepository;

import io.digisic.bank.model.Budget;

public interface BudgetRepository extends CrudRepository<Budget, Long> {

	List<Budget> findByUsername(String username);

	Optional<Budget> findByUsernameAndCategoryCode(String username, String categoryCode);

	Optional<Budget> findByIdAndUsername(Long id, String username);

	long deleteByUsername(String username);
}
