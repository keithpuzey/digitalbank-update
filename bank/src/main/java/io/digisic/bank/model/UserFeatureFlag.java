package io.digisic.bank.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/*
 * Per-user feature toggle state. Keyed by username (not a FK to users) so that
 * flags never block user deletion; UserService.deleteUser cleans them up.
 */
@Entity
@Table(name = "user_feature_flag",
       uniqueConstraints = @UniqueConstraint(columnNames = {"username", "feature_key"}))
public class UserFeatureFlag {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, updatable = false)
	private Long id;

	@Column(name = "username", nullable = false)
	private String username;

	@Column(name = "feature_key", nullable = false, length = 64)
	private String featureKey;

	@Column(name = "enabled", nullable = false)
	private boolean enabled;

	public UserFeatureFlag() {}

	public UserFeatureFlag(String username, String featureKey, boolean enabled) {
		this.username = username;
		this.featureKey = featureKey;
		this.enabled = enabled;
	}

	public Long getId() { return id; }
	public String getUsername() { return username; }
	public String getFeatureKey() { return featureKey; }
	public boolean isEnabled() { return enabled; }
	public void setEnabled(boolean enabled) { this.enabled = enabled; }
}
