package io.digisic.bank.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.CrudRepository;

import io.digisic.bank.model.ScheduledPayment;

public interface ScheduledPaymentRepository extends CrudRepository<ScheduledPayment, Long> {

	List<ScheduledPayment> findByUsernameOrderByCreatedDateDesc(String username);

	Optional<ScheduledPayment> findByIdAndUsername(Long id, String username);

	List<ScheduledPayment> findByStatusAndNextPaymentDateLessThanEqual(ScheduledPayment.Status status, LocalDate date);

	long countByPayeeIdAndStatus(Long payeeId, ScheduledPayment.Status status);

	long deleteByUsername(String username);
}
