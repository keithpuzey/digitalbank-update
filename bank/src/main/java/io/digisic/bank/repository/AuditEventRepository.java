package io.digisic.bank.repository;

import java.util.Date;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import io.digisic.bank.model.AuditEvent;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long>, JpaSpecificationExecutor<AuditEvent> {

	long countByActionAndTimestampAfter(String action, Date after);

	long countByActionAndChannelAndTimestampAfter(String action, String channel, Date after);
}
