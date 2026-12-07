package io.digisic.bank.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.CrudRepository;

import io.digisic.bank.model.Payee;

public interface PayeeRepository extends CrudRepository<Payee, Long> {

	List<Payee> findByUsernameOrderByNameAsc(String username);

	Optional<Payee> findByIdAndUsername(Long id, String username);

	long deleteByUsername(String username);
}
