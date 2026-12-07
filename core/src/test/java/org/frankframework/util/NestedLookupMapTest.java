package org.frankframework.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

class NestedLookupMapTest {

	@Test
	void getCaseInsensitive() {
		// Arrange
		Map<String, Object> map = new NestedLookupMap<>();
		map.put("MyKey", 1);

		// Act / Assert
		assertEquals(1, map.get("MyKey"));
		assertEquals(1, map.get("mykey"));
		assertEquals(1, map.get("MYKEY"));
	}

	@Test
	void containsKeyCaseInsensitive() {
		// Arrange
		Map<String, Object> map = new NestedLookupMap<>();
		map.put("MyKey", 1);

		// Act / Assert
		assertThat(map).containsKey("MyKey")
				.containsKey("mykey")
				.containsKey("MYKEY")
				.doesNotContainKey("not-there");
	}

	@Test
	void getFromNestedMap() {
		// Arrange
		Map<String, Object> nestedMap = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		nestedMap.put("a", 1);
		nestedMap.put("b", 2);

		Map<String, Object> map = new NestedLookupMap<>();
		map.put("nested", nestedMap);
		map.put("nested.b", 3);

		// Act / Assert
		assertEquals(1, map.get("nested.a"));
		assertEquals(1, map.get("Nested.A"));
		assertEquals(1, map.get("NESTED.A"));
		assertEquals(3, map.get("nested.b")); // Key from nested map is overridden by the direct key `nested.b` in the top level map
		assertNull(map.get("nested.nothing"));
		assertNull(map.get("nested.b.nothing"));
		assertNull(map.get("a"));

		Object nested2 = map.get("nested");
		//noinspection unchecked
		Map<String, Object> nestedMap2 = assertInstanceOf(Map.class, nested2);
		assertEquals(1, nestedMap2.get("a"));
		assertEquals(1, nestedMap2.get("A"));
		assertEquals(3, nestedMap2.get("b"));
		assertEquals(3, nestedMap2.get("B"));

		Object nested3 = map.get("NESTED");
		//noinspection unchecked
		Map<String, Object> nestedMap3 = assertInstanceOf(Map.class, nested3);
		assertEquals(1, nestedMap3.get("a"));
		assertEquals(1, nestedMap3.get("A"));
		assertEquals(3, nestedMap3.get("b"));
		assertEquals(3, nestedMap3.get("B"));
	}

	@Test
	void testPutAndGetWithEmptyMap() {
		// Arrange
		Map<String, Object> map = new NestedLookupMap<>();

		// Return a NULL before putting in the empty map
		assertNull(map.get("empty"));

		// Put in an empty map
		Map<String, Object> emptyMap = new HashMap<>();
		map.put("empty", emptyMap);

		// Act
		Object result = map.get("empty");

		// Assert
		// Now we should get that empty map
		assertInstanceOf(Map.class, result);

		// Put in another value, that would be a sub-key of that previously empty map
		map.put("empty.field1", 1);
		Object result2 = map.get("empty");
		//noinspection unchecked
		Map<String, Object> map1 = assertInstanceOf(Map.class, result2);

		assertThat(map1).isNotEmpty()
				.containsEntry("field1", 1);

	}

	@Test
	void containsKeyWithNestedMap() {
		// Arrange
		Map<String, Object> nestedMap = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		nestedMap.put("a", 1);
		nestedMap.put("b", 2);

		Map<String, Object> map = new NestedLookupMap<>();
		map.put("nested", nestedMap);
		map.put("nested.b", 3);

		// Act / Assert
		assertThat(map).containsKey("nested.a")
				.containsKey("Nested.A")
				.containsKey("NESTED.A")
				.containsKey("nested.b")
				.doesNotContainKey("a")
				.doesNotContainKey("nested.nothing")
				.doesNotContainKey("nested.b.nothing");
	}

	@Test
	void supportsNullValues() {
		// Arrange
		Map<String, Object> map = new NestedLookupMap<>();

		// Act
		map.put("a", null);

		// Assert
		assertTrue(map.containsKey("a"));
		assertNull(map.get("a"));
	}

	@Test
	void nullOrNonStringKeyAlwaysReturnsNullValue() {
		// Arrange
		Map<String, Object> map = new NestedLookupMap<>();
		map.put("a", null);

		// Act / Assert
		assertNull(map.get(null));
		assertNull(map.get(new Object()));
	}

	@Test
	void neverContainsNullOrNonStringKey() {
		// Arrange
		Map<String, Object> map = new NestedLookupMap<>();
		map.put("a", null);

		// Act / Assert
		assertThat(map).doesNotContainKey(null);
		assertFalse(map.containsKey(new Object()), "NestedLookupMap must not contain key of non-String type");
	}
}
