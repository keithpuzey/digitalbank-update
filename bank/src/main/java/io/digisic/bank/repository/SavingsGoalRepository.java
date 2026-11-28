package io.digisic.bank.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.CrudRepository;

import io.digisic.bank.model.SavingsGoal;

public interface SavingsGoalRepository extends CrudRepository<SavingsGoal, Long> {

	List<SavingsGoal> findByUsernameOrderByCreatedDateAsc(String username);

	Optional<SavingsGoal> findByIdAndUsername(Long id, String username);

	long deleteByUsername(String username);
}
