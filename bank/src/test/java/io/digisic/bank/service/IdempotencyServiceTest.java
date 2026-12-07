package io.digisic.bank.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

class IdempotencyServiceTest {

	private final IdempotencyService service = new IdempotencyService();

	@Test
	void sameKeyReplaysFirstSuccessfulResponse() {
		AtomicInteger runs = new AtomicInteger();
		ResponseEntity<?> first = service.execute("jsmith", "key-1", () -> ResponseEntity.status(201).body(runs.incrementAndGet()));
		ResponseEntity<?> second = service.execute("jsmith", "key-1", () -> ResponseEntity.status(201).body(runs.incrementAndGet()));
		assertEquals(1, runs.get());
		assertEquals(first.getBody(), second.getBody());

		// Keys are per user, and requests without a key always run
		service.execute("nsmith", "key-1", () -> ResponseEntity.ok(runs.incrementAndGet()));
		service.execute("jsmith", null, () -> ResponseEntity.ok(runs.incrementAndGet()));
		assertEquals(3, runs.get());
	}

	@Test
	void failuresAreNotRemembered() {
		AtomicInteger runs = new AtomicInteger();
		assertThrows(IllegalArgumentException.class, () -> service.execute("jsmith", "key-2", () -> {
			runs.incrementAndGet();
			throw new IllegalArgumentException("Insufficient funds");
		}));
		service.execute("jsmith", "key-2", () -> ResponseEntity.badRequest().body(runs.incrementAndGet()));
		service.execute("jsmith", "key-2", () -> ResponseEntity.ok(runs.incrementAndGet()));
		assertEquals(3, runs.get());
	}
}
