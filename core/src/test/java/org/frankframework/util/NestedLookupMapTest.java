package org.frankframework.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCollection;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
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
				.containsKey("nested")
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
		//noinspection SuspiciousMethodCalls
		assertNull(map.get(new Object()), "NestedLookupMap must not contain key of non-String type");
	}

	@Test
	void neverContainsNullOrNonStringKey() {
		// Arrange
		Map<String, Object> map = new NestedLookupMap<>();
		map.put("a", null);

		// Act / Assert
		assertThat(map).doesNotContainKey(null);
		//noinspection SuspiciousMethodCalls
		assertFalse(map.containsKey(new Object()), "NestedLookupMap must not contain key of non-String type");
	}

	@Test
	void testEquals1() {
		// Arrange
		Map<String, Object> map1 = new NestedLookupMap<>();
		Map<String, Object> map2 = new NestedLookupMap<>();

		fillMapForTest(map1);
		fillMapForTest(map2);

		// Act / Assert
		assertMapsEqual(map1, map2);

		// Test hashcode-equality only when both are instance of NestedLookupMap
		assertEquals(map1.hashCode(), map2.hashCode());

		map2.remove("b");
		assertMapsNotEqual(map1, map2, false);

		// Test hashcode-equality only when both are instance of NestedLookupMap
		assertNotEquals(map1.hashCode(), map2.hashCode());

		// Add a new key, should still be not equal
		map2.put("e", 5);
		assertMapsNotEqual(map1, map2, false);

		// Test hashcode-equality only when both are instance of NestedLookupMap
		// TODO: Why are these equal when maps are not? assertNotEquals(map1.hashCode(), map2.hashCode());
	}

	private static void assertMapsNotEqual(Map<String, Object> map1, Map<String, Object> map2, boolean expectKeySetEquals) {
		assertNotEquals(map1, map2);
		assertNotEquals(map2, map1); // Verify both ways

		assertNotEquals(map1.entrySet(), map2.entrySet());
		assertNotEquals(map2.entrySet(), map1.entrySet());

		if (expectKeySetEquals) {
			assertEquals(map1.keySet(), map2.keySet());
			assertEquals(map2.keySet(), map1.keySet());
		} else {
			assertNotEquals(map1.keySet(), map2.keySet());
			assertNotEquals(map2.keySet(), map1.keySet());
		}

		// do not test direct equality of values-collection unless both maps implement NestedLookupMap, HashMap value-collection doesn't implement equals() so will fail
		if (map1 instanceof NestedLookupMap<Object> &&  map2 instanceof NestedLookupMap) {
			assertNotEquals(map1.values(), map2.values());
			assertNotEquals(map2.values(), map1.values());
		}
		assertThatCollection(map1.values()).doesNotContainSequence(map2.values());
	}

	private static void assertMapsEqual(Map<String, Object> map1, Map<String, Object> map2) {
		assertEquals(map1, map2);
		assertEquals(map2, map1); // Verify both ways

		assertEquals(map1.entrySet(), map2.entrySet());
		assertEquals(map2.entrySet(), map1.entrySet());

		assertEquals(map1.keySet(), map2.keySet());
		assertEquals(map2.keySet(), map1.keySet());

		// do not test direct equality of values-collection unless both maps implement NestedLookupMap, HashMap value-collection doesn't implement equals() so will fail
		if (map1 instanceof NestedLookupMap<Object> &&  map2 instanceof NestedLookupMap) {
			assertEquals(map1.values(), map2.values());
			assertEquals(map2.values(), map1.values());
		}
		assertThatCollection(map1.values()).containsExactlyElementsOf(map2.values());
		assertThatCollection(map2.values()).containsExactlyElementsOf(map1.values());
	}

	@Test
	void testEquals2() {
		// Arrange
		Map<String, Object> map1 = new NestedLookupMap<>();
		Map<String, Object> map2 = new HashMap<>();

		fillMapForTest(map1);
		fillMapForTest(map2);

		// Act / Assert
		assertMapsEqual(map1, map2);

		// Remove a key to make maps not equal
		map2.remove("b");
		assertMapsNotEqual(map1, map2, false);

		// Add a new key, should still be not equal
		map2.put("e", 5);
		assertMapsNotEqual(map1, map2, false);
	}

	@Test
	void testEquals3() {
		// Arrange
		Map<String, Object> map = new NestedLookupMap<>();
		fillMapForTest(map);

		// Act / Assert
		//noinspection EqualsWithItself
		assertEquals(map, map);
	}

	@Test
	void testEquals4() {
		// Arrange
		Map<String, Object> map1 = new NestedLookupMap<>();
		fillMapForTest(map1);

		// Act // Assert
		assertNotEquals(Set.of(), map1); // should not match
	}

	@Test
	void testEquals5() {
		// Arrange
		Map<String, Object> map1 = new NestedLookupMap<>();
		Map<String, Object> map2 = new HashMap<>();
		fillMapForTest(map1);
		fillMapForTest(map2);

		assertMapsEqual(map1, map2);

		Object previous1 = map2.put("a", 5);// Change top-level entry
		assertMapsNotEqual(map1, map2, true);
		assertEquals(1, previous1);

		fillMapForTest(map2);
		Object previous2 = map2.put("nested.c", 5);// Change nested entry
		assertMapsNotEqual(map1, map2, true);
		assertEquals(3, previous2);
	}

	@Test
	void testContainsKeyAndRemove() {
		// Arrange
		Map<String, Object> map = new NestedLookupMap<>();
		fillMapForTest(map);

		// Act // Assert
		assertThat(map).containsKey("a")
				.containsKey("nested.c")
				.containsKey("nested")
		;

		// Act
		Object a = map.remove("a");

		// Assert
		assertThat(map).doesNotContainKey("a");
		assertEquals(1, a);

		// Act
		Object c = map.remove("nested.c");

		// Assert
		assertThat(map).doesNotContainKey("nested.c")
				.containsKey("nested");
		assertEquals(3, c);

		// Act
		Object nested = map.remove("nested");

		// Assert
		assertThat(map).doesNotContainKey("nested");
		//noinspection unchecked
		Map<String,?> nestedMap = assertInstanceOf(Map.class, nested);
		assertThat(nestedMap).containsKey("d"); // Should give the sub-key, not full key!
	}

	@Test
	void testCopyConstructor() {
		// Arrange
		Map<String, Object> map1 = new HashMap<>();
		fillMapForTest(map1);

		// Act
		Map<String, Object> map2 = new NestedLookupMap<>(map1);

		// Assert
		assertMapsEqual(map1, map2);
	}

	@Test
	void testToString() {
		// Arrange
		Map<String, Object> map = new NestedLookupMap<>();
		fillMapForTest(map);

		// Act
		String resultMap = map.toString();
		String resultEntrySet = map.entrySet().toString();
		String resultKeySet = map.keySet().toString();
		String resultValues = map.values().toString();

		// Assert
		assertEquals("{a=1, b=null, nested.c=3, nested.d=4}", resultMap);
		assertEquals("[a=1, b=null, nested.c=3, nested.d=4]", resultEntrySet);
		assertEquals("[a, b, nested.c, nested.d]", resultKeySet);
		assertEquals("[1, null, 3, 4]", resultValues);

	}

	void fillMapForTest(Map<String, Object> map) {
		map.clear();
		map.put("a", 1);
		map.put("b", null);
		map.put("nested.c", 3);
		map.put("nested.d", 4);
	}
}
