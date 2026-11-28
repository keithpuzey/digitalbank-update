package io.digisic.bank.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.CrudRepository;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.UserFeatureFlag;

public interface UserFeatureFlagRepository extends CrudRepository<UserFeatureFlag, Long> {

	List<UserFeatureFlag> findByUsername(String username);

	Optional<UserFeatureFlag> findByUsernameAndFeatureKey(String username, String featureKey);

	List<UserFeatureFlag> findByFeatureKeyAndEnabledTrue(String featureKey);

	@Transactional
	void deleteByUsername(String username);
}
