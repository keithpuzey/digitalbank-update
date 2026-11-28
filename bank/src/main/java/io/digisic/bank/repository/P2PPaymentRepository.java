package io.digisic.bank.repository;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import io.digisic.bank.model.P2PPayment;
import io.digisic.bank.model.security.Users;

public interface P2PPaymentRepository extends CrudRepository<P2PPayment, Long> {

	List<P2PPayment> findBySenderUsernameOrRecipientUsernameOrderByCreatedAtDesc(String sender, String recipient);

	P2PPayment findByReference(String reference);

	boolean existsByReference(String reference);

	@Query("SELECT COALESCE(SUM(p.amount), 0) FROM P2PPayment p "
			+ "WHERE p.senderUsername = :username AND p.createdAt >= :since AND p.status = :status")
	BigDecimal sumSentSince(@Param("username") String username, @Param("since") Date since,
			@Param("status") String status);

	@Query("SELECT u FROM Users u WHERE LOWER(u.username) = :identifier "
			+ "OR LOWER(u.userProfile.emailAddress) = :identifier")
	List<Users> findUsersByLowerUsernameOrEmail(@Param("identifier") String lowerIdentifier);

	@Modifying
	@Query("DELETE FROM P2PPayment p WHERE p.senderUsername = :username OR p.recipientUsername = :username")
	int deleteAllForUsername(@Param("username") String username);
}
