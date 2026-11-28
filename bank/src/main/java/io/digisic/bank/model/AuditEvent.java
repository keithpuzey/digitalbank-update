package io.digisic.bank.model;

import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;

@Entity
@Table(name = "audit_event", indexes = {
		@Index(name = "idx_audit_ts", columnList = "event_time"),
		@Index(name = "idx_audit_actor", columnList = "actor") })
public class AuditEvent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "event_time", nullable = false)
	private Date timestamp;

	@Column(name = "actor", length = 128)
	private String actor;

	@Column(name = "action", length = 64, nullable = false)
	private String action;

	@Column(name = "target", length = 128)
	private String target;

	@Column(name = "details", length = 512)
	private String details;

	@Column(name = "success", nullable = false)
	private boolean success = true;

	public AuditEvent() {}

	public AuditEvent(String actor, String action, String target, String details, boolean success) {
		this.timestamp = new Date();
		this.actor = actor;
		this.action = action;
		this.target = target;
		this.details = details != null && details.length() > 512 ? details.substring(0, 512) : details;
		this.success = success;
	}

	public Long getId() { return id; }
	public Date getTimestamp() { return timestamp; }
	public String getActor() { return actor; }
	public String getAction() { return action; }
	public String getTarget() { return target; }
	public String getDetails() { return details; }
	public boolean isSuccess() { return success; }
}
