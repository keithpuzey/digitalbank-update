package io.digisic.bank.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.DebitCard;

@Repository
public interface DebitCardRepository extends JpaRepository<DebitCard, Long> {

	List<DebitCard> findByUsernameOrderByCreatedDateDesc(String username);

	List<DebitCard> findByUsernameAndAccountIdAndStatusIn(String username, Long accountId, Collection<String> statuses);

	@Transactional
	long deleteByUsername(String username);
}
