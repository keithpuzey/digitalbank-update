package io.digisic.bank.repository;

import java.util.Date;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.digisic.bank.model.AuditEvent;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long>, JpaSpecificationExecutor<AuditEvent> {

	long countByActionAndTimestampAfter(String action, Date after);

	long countByActionAndChannelAndTimestampAfter(String action, String channel, Date after);

	long countByTimestampAfter(Date after);

	long countBySuccessAndTimestampAfter(boolean success, Date after);

	/*
	 * Narrow projection for the dashboard's audit activity report, so it does not load whole entities.
	 * Columns: timestamp, action, channel, location, success.
	 */
	@Query("select e.timestamp, e.action, e.channel, e.location, e.success from AuditEvent e "
			+ "where e.timestamp >= :from and e.timestamp < :to")
	List<Object[]> findActivity(@Param("from") Date from, @Param("to") Date to);

	/* Sign-in events for the sign-in methods report. Columns: auth_method, details, channel, success, timestamp. */
	@Query("select e.authMethod, e.details, e.channel, e.success, e.timestamp from AuditEvent e "
			+ "where e.action in ('LOGIN_SUCCESS','LOGIN_FAILURE') and e.timestamp >= :from")
	List<Object[]> findSignIns(@Param("from") Date from);
}
