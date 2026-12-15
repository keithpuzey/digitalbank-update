package io.digisic.bank.feature;

import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import io.digisic.bank.model.UserFeatureFlag;
import io.digisic.bank.repository.UserFeatureFlagRepository;

/*
 * Per-user feature flags persisted in the user_feature_flag table.
 * Template helpers (isEnabled/isRecent/remainingMs/menuModel) resolve the
 * currently authenticated user; anonymous requests always see flags as off.
 */
@Service("featureFlags")   // bean name lets Thymeleaf call @featureFlags.xxx
public class FeatureFlagService {

    private static final String REQUEST_CACHE_ATTR = FeatureFlagService.class.getName() + ".enabled";

    @Autowired private UserFeatureFlagRepository repository;

    public boolean isEnabled(String username, String key) {
        Feature f = Feature.fromKey(key);
        if (username == null) return false;
        return repository.findByUsernameAndFeatureKey(username, key)
                .map(UserFeatureFlag::isEnabled).orElse(f.isDefaultEnabled());
    }

    /** Flips the flag for the given user, persists it and returns the new value. */
    @Transactional
    public boolean toggle(String username, String key) {
        Feature f = Feature.fromKey(key);
        UserFeatureFlag flag = repository.findByUsernameAndFeatureKey(username, key)
                .orElseGet(() -> new UserFeatureFlag(username, key, f.isDefaultEnabled()));
        flag.setEnabled(!flag.isEnabled());
        repository.save(flag);
        clearRequestCache();
        return flag.isEnabled();
    }

    public void deleteAllForUser(String username) {
        repository.deleteByUsername(username);
        clearRequestCache();
    }

    /** Explicitly sets a user's flag (used by the admin back office). */
    @Transactional
    public void setEnabled(String username, String key, boolean enabled) {
        Feature.fromKey(key);
        UserFeatureFlag flag = repository.findByUsernameAndFeatureKey(username, key)
                .orElseGet(() -> new UserFeatureFlag(username, key, enabled));
        flag.setEnabled(enabled);
        repository.save(flag);
        clearRequestCache();
    }

    /** Usernames that currently have the feature switched on. */
    public Set<String> enabledUsernames(String key) {
        Feature.fromKey(key);
        Set<String> names = new HashSet<>();
        for (UserFeatureFlag flag : repository.findByFeatureKeyAndEnabledTrue(key)) names.add(flag.getUsername());
        return names;
    }

    /** Whether the feature is on for the currently authenticated user. */
    public boolean isEnabled(String key) {
        return enabledForCurrentUser().contains(Feature.fromKey(key));
    }

    /** True if the feature is on AND the event happened within the feature's window. */
    public boolean isRecent(String key, Date when) {
        return remainingMs(key, when) > 0;
    }

    /** Milliseconds left before the badge should disappear (0 if off/expired). */
    public long remainingMs(String key, Date when) {
        Feature f = Feature.fromKey(key);
        if (when == null || !isEnabled(key)) return 0;
        return remainingMs(f, when.getTime(), System.currentTimeMillis());
    }

    static long remainingMs(Feature f, long eventMs, long nowMs) {
        return Math.max(f.getDurationMs() - (nowMs - eventMs), 0);
    }

    /** Model for the avatar menu. */
    public List<Map<String, Object>> menuModel() {
        Set<Feature> enabled = enabledForCurrentUser();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Feature f : Feature.values()) {
            Map<String, Object> m = new HashMap<>();
            m.put("key", f.getKey());
            m.put("label", f.getLabel());
            m.put("icon", f.getIcon());
            m.put("enabled", enabled.contains(f));
            list.add(m);
        }
        return list;
    }

    @SuppressWarnings("unchecked")
    private Set<Feature> enabledForCurrentUser() {
        String username = currentUsername();
        if (username == null) return Collections.emptySet();

        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            Object cached = attrs.getAttribute(REQUEST_CACHE_ATTR, RequestAttributes.SCOPE_REQUEST);
            if (cached != null) return (Set<Feature>) cached;
        }

        Set<Feature> enabled = EnumSet.noneOf(Feature.class);
        for (Feature f : Feature.values()) if (f.isDefaultEnabled()) enabled.add(f);
        for (UserFeatureFlag flag : repository.findByUsername(username)) {
            Arrays.stream(Feature.values())
                  .filter(f -> f.getKey().equals(flag.getFeatureKey()))
                  .findFirst().ifPresent(f -> { if (flag.isEnabled()) enabled.add(f); else enabled.remove(f); });
        }
        if (attrs != null) attrs.setAttribute(REQUEST_CACHE_ATTR, enabled, RequestAttributes.SCOPE_REQUEST);
        return enabled;
    }

    private void clearRequestCache() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs != null) attrs.removeAttribute(REQUEST_CACHE_ATTR, RequestAttributes.SCOPE_REQUEST);
    }

    private static String currentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) return null;
        return auth.getName();
    }
}
