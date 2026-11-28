package io.digisic.bank.controller.web;

import java.security.Principal;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import io.digisic.bank.feature.Feature;
import io.digisic.bank.feature.FeatureFlagService;
import io.digisic.bank.service.AuditService;

@RestController
@RequestMapping("/user/features")
public class FeatureController {

    @Autowired private FeatureFlagService featureFlags;
    @Autowired private AuditService auditService;

    /*
     * durationMs and serverTimeMs let the page render badges immediately when a
     * feature is switched on, using server time to avoid client clock skew.
     */
    @PostMapping("/{key}/toggle")
    public Map<String, Object> toggle(Principal principal, @PathVariable String key) {
        Feature feature;
        try {
            feature = Feature.fromKey(key);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
        boolean enabled = featureFlags.toggle(principal.getName(), key);
        auditService.record(AuditService.FEATURE_TOGGLE, key, enabled ? "enabled" : "disabled");
        return Map.of("key", key,
                      "enabled", enabled,
                      "durationMs", feature.getDurationMs(),
                      "serverTimeMs", System.currentTimeMillis());
    }
}