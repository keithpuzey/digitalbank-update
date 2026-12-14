package io.digisic.bank.platform;

import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Marketing copy for each demo's public business website (headline, offers, pricing table, footer ...).
 * One JSON file per vertical under classpath:site/{key}.json, so the copy can be edited without touching code.
 */
@Component
public class SiteContent {

    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, Map<String, Object>> cache = new ConcurrentHashMap<>();

    /** The content for a vertical, or null when it has no website copy. */
    public Map<String, Object> get(String key) {
        if (key == null) return null;
        Map<String, Object> m = cache.computeIfAbsent(key, k -> {
            ClassPathResource r = new ClassPathResource("site/" + k + ".json");
            if (!r.exists()) return Map.of();
            try (InputStream in = r.getInputStream()) {
                return mapper.readValue(in, new TypeReference<Map<String, Object>>() { });
            } catch (Exception e) {
                return Map.of();
            }
        });
        return m.isEmpty() ? null : m;
    }
}
