package io.digisic.bank.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import io.digisic.bank.model.Notification;
import io.digisic.bank.model.security.Users;

public interface NotificationRepository extends CrudRepository<Notification, Long> {

	List<Notification> findByUsers(Users paramUsers);

	List<Notification> findAll();

	List<Notification> findByUsersOrderByTimestampDescIdDesc(Users user);

	List<Notification> findTop8ByUsersOrderByTimestampDescIdDesc(Users user);

	Optional<Notification> findByIdAndUsers(Long id, Users user);

	@Query("select count(n) from Notification n where n.users = :user and (n.read is null or n.read = false)")
	long countUnread(@Param("user") Users user);

	long countByUsers(Users user);
}
