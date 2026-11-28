package io.digisic.bank.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.UserCurrency;

public interface UserCurrencyRepository extends JpaRepository<UserCurrency, Long> {

	Optional<UserCurrency> findByUsername(String username);

	@Transactional
	void deleteByUsername(String username);
}
