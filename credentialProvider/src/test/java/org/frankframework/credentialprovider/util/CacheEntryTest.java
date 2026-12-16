package org.frankframework.credentialprovider.util;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class CacheEntryTest {

	private static final int LONG_TTL_MS = 60_000;
	private static final int SHORT_TTL_MS = 10;
	private static final Duration WAIT = Duration.ofMillis(SHORT_TTL_MS * 5L);
	private static final Duration TIMEOUT = Duration.ofSeconds(1);

	@Test
	void defaultConstructorIsExpired() {
		CacheEntry<String> entry = new CacheEntry<>();

		assertTrue(entry.isExpired());
		assertNull(entry.getValue());
	}

	@Test
	void isNotExpiredWithinTimeToLive() {
		CacheEntry<String> entry = new CacheEntry<>("value", LONG_TTL_MS);

		assertFalse(entry.isExpired());
	}

	@Test
	void isExpiredAfterTimeToLive() {
		CacheEntry<String> entry = new CacheEntry<>("value", SHORT_TTL_MS);

		await().atMost(TIMEOUT).until(entry::isExpired);
	}

	@Test
	void isExpiredWithTimeToLiveInThePast() {
		CacheEntry<String> entry = new CacheEntry<>("value", -1000);

		assertTrue(entry.isExpired());
	}

	@Test
	void neverExpiresWithTimeToLiveMinusOne() {
		CacheEntry<String> entry = new CacheEntry<>("value", -1);

		await().during(WAIT).atMost(TIMEOUT).until(() -> !entry.isExpired());
	}

	@Test
	void getValue() {
		CacheEntry<String> entry = new CacheEntry<>("value", LONG_TTL_MS);

		assertEquals("value", entry.getValue());
	}

	@Test
	void getValueStillReturnsValueWhenExpired() {
		CacheEntry<String> entry = new CacheEntry<>("value", -1000);

		assertTrue(entry.isExpired());
		assertEquals("value", entry.getValue());
	}

	@Test
	void getValueNull() {
		CacheEntry<String> entry = new CacheEntry<>(null, LONG_TTL_MS);

		assertNull(entry.getValue());
		assertFalse(entry.isExpired());
	}

	@Test
	void update() {
		CacheEntry<String> entry = new CacheEntry<>("old", LONG_TTL_MS);

		entry.update("new", LONG_TTL_MS);

		assertEquals("new", entry.getValue());
		assertFalse(entry.isExpired());
	}

	@Test
	void updateRenewsExpiredEntry() {
		CacheEntry<String> entry = new CacheEntry<>();
		assertTrue(entry.isExpired());

		entry.update("value", LONG_TTL_MS);

		assertEquals("value", entry.getValue());
		assertFalse(entry.isExpired());
	}

	@Test
	void updateCanExpireEntry() {
		CacheEntry<String> entry = new CacheEntry<>("value", LONG_TTL_MS);

		entry.update("value", -1000);

		assertTrue(entry.isExpired());
	}

	@Test
	void updateWithTimeToLiveMinusOneNeverExpires() {
		CacheEntry<String> entry = new CacheEntry<>("old", SHORT_TTL_MS);

		entry.update("new", -1);

		await().during(WAIT).atMost(TIMEOUT).until(() -> !entry.isExpired());
		assertEquals("new", entry.getValue());
	}

	@Test
	void updateFromNeverExpiringToExpiring() {
		CacheEntry<String> entry = new CacheEntry<>("value", -1);

		entry.update("value", SHORT_TTL_MS);

		await().atMost(TIMEOUT).until(entry::isExpired);
	}

	@Test
	void updateWithNullValue() {
		CacheEntry<String> entry = new CacheEntry<>("value", LONG_TTL_MS);

		entry.update(null, LONG_TTL_MS);

		assertNull(entry.getValue());
		assertFalse(entry.isExpired());
	}
}
