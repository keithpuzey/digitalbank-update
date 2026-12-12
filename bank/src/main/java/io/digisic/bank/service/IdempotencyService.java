package io.digisic.bank.service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

/*
 * Replays the first response for a repeated Idempotency-Key, so a mobile client retrying a
 * money-moving request after a timeout cannot pay twice. In memory, per user, 24 hours,
 * bounded; only successful (2xx) responses are remembered.
 */
@Service
public class IdempotencyService {

	public static final String HEADER = "Idempotency-Key";
	static final Duration TTL = Duration.ofHours(24);
	static final int MAX_ENTRIES = 10_000;
	static final int MAX_KEY_LENGTH = 100;

	private record CachedResponse(ResponseEntity<?> response, Instant created) {}

	private final Map<String, CachedResponse> cache = new LinkedHashMap<>(256, 0.75f, false) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, CachedResponse> eldest) {
			return size() > MAX_ENTRIES;
		}
	};

	public ResponseEntity<?> execute(String username, String key, Supplier<ResponseEntity<?>> action) {
		if (key == null || key.isBlank()) {
			return action.get();
		}
		if (key.length() > MAX_KEY_LENGTH) {
			throw new IllegalArgumentException(HEADER + " can be at most " + MAX_KEY_LENGTH + " characters.");
		}
		String cacheKey = username + "\u0000" + key;
		// One request per key at a time; the lock is per key string instance in the pool.
		synchronized (cacheKey.intern()) {
			CachedResponse existing;
			synchronized (cache) {
				existing = cache.get(cacheKey);
				if (existing != null && existing.created().plus(TTL).isBefore(Instant.now())) {
					cache.remove(cacheKey);
					existing = null;
				}
			}
			if (existing != null) {
				return existing.response();
			}
			ResponseEntity<?> response = action.get();
			if (response.getStatusCode().is2xxSuccessful()) {
				synchronized (cache) {
					cache.put(cacheKey, new CachedResponse(response, Instant.now()));
				}
			}
			return response;
		}
	}
}
