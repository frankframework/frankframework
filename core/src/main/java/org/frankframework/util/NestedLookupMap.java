/*
   Copyright 2026 WeAreFrank!

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
*/
package org.frankframework.util;

import java.io.Serializable;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.Collection;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.Spliterator;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.LinkedCaseInsensitiveMap;

/**
 * Map implementation that allows looking up dotted keys in nested sub-maps. Only the master-map needs to be of type {@code NestedLookupMap},
 * sub-maps can be of any type.
 * Key lookup in the master map is also case-insensitive. If sub-maps are case-insensitive as well, then those parts can also be retrieved
 * case-insensitive; however that depends on the actual submap-implementation type.
 * Map keys are always Strings.
 *
 * @param <V> Type of the values in the map.
 */
public class NestedLookupMap<V> implements Map<@NonNull String, @NonNull V>, Serializable {
	@SuppressWarnings("java:S1948") // Sonar Says: Field should be Serializable... But the class implements Serializable so all Ok??
	private final LinkedCaseInsensitiveMap<@NonNull V> backingMap;
	@SuppressWarnings("java:S1948") // Sonar Says: Field should be Serializable... But the class implements Serializable so all Ok??
	private final LinkedCaseInsensitiveMap<@NonNull NestedLookupMap<V>> subMaps;

	@SuppressWarnings({ "rawtypes", "unchecked" })
	private @Nullable V getRealValue(@Nullable V value) {
		if (value instanceof NestedLookupMap nestedLookupMap) {
			return (V) nestedLookupMap;
		}
		if (value instanceof Map<?, ?> map) {
			return (V) new NestedLookupMap<>((Map<String, V>) map);
		}
		return value;
	}

	public NestedLookupMap() {
		backingMap = new LinkedCaseInsensitiveMap<>();
		subMaps = new LinkedCaseInsensitiveMap<>();
	}

	NestedLookupMap(@NonNull Map<@NonNull String, @NonNull V> other) {
		this();
		putAll(other);
	}

	private NestedLookupMap(String dummy) {
		this();
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj) return true;
		if (obj instanceof NestedLookupMap<?> other) {
			if (this.size() != other.size()) return false;
			return backingMap.equals(other.backingMap) && subMaps.equals(other.subMaps);
		}
		if (obj instanceof Map<?, ?> other) {
			if (this.size() != other.size()) return false;
			return other.entrySet().stream().allMatch(this::containsEnty);
		}
		return false;
	}

	public boolean containsEnty(@NonNull Entry<?, ?> entry) {
		if (entry.getValue() == null) {
			return containsKey(entry.getKey()) && get(entry.getKey()) == null;
		}
		return entry.getValue().equals(this.get(entry.getKey()));
	}

	@Override
	public int hashCode() {
		return (int) (backingMap.hashCode() * 31L +  subMaps.hashCode());
	}

	@Override
	public String toString() {
		return entrySet().stream()
				.map(entry -> entry.getKey() + "=" + entry.getValue())
				.collect(Collectors.joining(", ", "{", "}"));
	}

	private record KeyParts(String parentKey, String subKey) {
		static KeyParts of(String key) {
			String[] parts = key.split("\\.", 2);
			return new KeyParts(parts[0], parts[1]);
		}
	}

	protected <K, R> @Nullable R doWithKey(@Nullable K key, @NonNull Function<K, R> inThisMap, @NonNull BiFunction<String, NestedLookupMap<V>, R> inSubMap) {
		if (!(key instanceof String strKey)) return null;
		if (!strKey.contains(".")) {
			return inThisMap.apply(key);
		}
		KeyParts parts = KeyParts.of(strKey);
		NestedLookupMap<V> subMap = subMaps.computeIfAbsent(parts.parentKey, NestedLookupMap::new);
		return inSubMap.apply(parts.subKey, subMap);
	}

	protected <K, R> @Nullable R doWithKeyValue(@Nullable K key, @Nullable V value, @NonNull Function<K, R> inThisMap, @NonNull BiFunction<String, NestedLookupMap<V>, R> inSubMap) {
		// TODO: This is WIP. Need this to better support some functions.
		if (!(key instanceof String strKey)) return null;
		V realValue = getRealValue(value);

		if (!strKey.contains(".") && !(realValue instanceof NestedLookupMap nlm)) {
			return inThisMap.apply(key);
		}
		KeyParts parts = KeyParts.of(strKey);
		NestedLookupMap<V> subMap = subMaps.computeIfAbsent(parts.parentKey, NestedLookupMap::new);
		return inSubMap.apply(parts.subKey, subMap);
	}

	/**
	 * Overridden `get` method to supported dot-separated keys to get values from nested sub-maps.
	 * @param key the key whose associated value is to be returned. A {@code NULL} key always returns value NULL.
	 * @return Value from (nested) map, or {@code NULL}.
	 */
	@SuppressWarnings("java:S2638") // Sonar false positive: Sonar thinks Map interface method has @NonNull return type
	@Override
	public @Nullable V get(@Nullable Object key) {
		//noinspection unchecked
		return doWithKey(key, k -> backingMap.containsKey(k) ? backingMap.get(k) : (V)subMaps.get(k),
				(strKey, subMap) -> subMap.get(strKey));
	}

	@Override
	public int size() {
		return backingMap.size() + subMaps.values().stream().mapToInt(NestedLookupMap::size).sum();
	}

	@Override
	public boolean isEmpty() {
		return backingMap.isEmpty() && subMaps.isEmpty();
	}

	@Override
	public boolean containsKey(Object key) {
		Boolean result = doWithKey(
				key, k -> backingMap.containsKey(k) || subMaps.containsKey(k),
				(strKey, subMap) -> subMap.containsKey(strKey)
		);
		return result != null && result;
	}

	@Override
	public boolean containsValue(Object value) {
		return backingMap.containsValue(value) || subMaps.values().stream().anyMatch(map -> map.containsValue(value));
	}

	@SuppressWarnings("java:S2638") // Sonar false positive: Sonar thinks Map interface method has @NonNull return type
	@Override
	public @Nullable V put(String key, @Nullable V value) {
		V realValue = getRealValue(value);
		//noinspection unchecked
		return doWithKey(key, k -> realValue instanceof NestedLookupMap<?> nlm ? (V)subMaps.put(k, (NestedLookupMap<V>) nlm) : backingMap.put(k, realValue),
				(strKey, subMap) -> subMap.put(strKey, realValue));
	}

	@SuppressWarnings({ "SuspiciousMethodCalls", "unchecked", "java:S2638" })
	@Override
	public @Nullable V remove(Object key) {
		return doWithKey(key, k -> backingMap.containsKey(k) ? backingMap.remove(k) : (V)subMaps.remove(k),
				(strKey, subMap) -> subMap.remove(strKey));
	}

	@Override
	public void putAll(@NonNull Map<? extends @NonNull String, ? extends @NonNull V> m) {
		m.forEach(this::put);
	}

	@Override
	public void clear() {
		backingMap.clear();
		subMaps.clear();
	}

	@Override
	public @NonNull Set<@NonNull String> keySet() {
		return new BackingKeySet();
	}

	@Override
	public @NonNull Collection<@NonNull V> values() {
		return new BackingValueCollection();
	}

	@Override
	public @NonNull Set<Entry<@NonNull String, @NonNull V>> entrySet() {
		return new BackingEntrySet();
	}

	@SuppressWarnings("java:S2638") // Sonar false positive: Sonar thinks Map interface method has @NonNull return type
	@Override
	public @Nullable V putIfAbsent(String key, @Nullable V value) {
		V realValue = getRealValue(value);
		//noinspection unchecked
		return doWithKey(key, k -> realValue instanceof NestedLookupMap<?> nlm ? (V)subMaps.putIfAbsent(k, (NestedLookupMap<V>) nlm) : backingMap.putIfAbsent(k, value),
				(strKey, subMap) -> subMap.putIfAbsent(strKey, value));
	}

	@SuppressWarnings("java:S2638") // Sonar false positive: Sonar thinks Map interface method has @NonNull return type
	@Override
	public @Nullable V compute(String key, @NonNull BiFunction<? super String, ? super V, ? extends V> remappingFunction) {
		return doWithKey(key, k -> backingMap.compute(k, remappingFunction),
				(strKey, subMap) -> subMap.compute(strKey, remappingFunction));
	}

	@SuppressWarnings("java:S2638") // Sonar false positive: Sonar thinks Map interface method has @NonNull return type
	@Override
	public @Nullable V computeIfPresent(String key, @NonNull BiFunction<? super String, ? super V, ? extends V> remappingFunction) {
		return doWithKey(key, k -> backingMap.computeIfPresent(k, remappingFunction),
				(strKey, subMap) -> subMap.computeIfPresent(strKey, remappingFunction));
	}

	@SuppressWarnings("java:S2638") // Sonar false positive: Sonar thinks Map interface method has @NonNull return type
	@Override
	public @Nullable V computeIfAbsent(String key, @NonNull Function<? super String, ? extends V> mappingFunction) {
		return doWithKey(key, k -> backingMap.computeIfAbsent(k, mappingFunction),
				(strKey, subMap) -> subMap.computeIfAbsent(strKey, mappingFunction));
	}

	private abstract class AbstractBackingCollection<S> implements Collection<S> {

		@Override
		public String toString() {
			return stream().map(this::itemToString).collect(Collectors.joining(", ", "[", "]"));
		}

		@Override
		public boolean equals(Object obj) {
			if (obj == this)
				return true;
			if (!(obj instanceof Collection<?> other))
				return false;

			if (other.size() != size())
				return false;

			return stream().allMatch(other::contains);
		}

		@Override
		public int hashCode() {
			return NestedLookupMap.this.hashCode();
		}

		@Override
		public int size() {
			return NestedLookupMap.this.size();
		}

		@Override
		public boolean isEmpty() {
			return NestedLookupMap.this.isEmpty();
		}

		@SuppressWarnings("SimplifyStreamApiCallChains")
		@Override
		public Object @NonNull [] toArray() {
			return this.stream().toArray();
		}

		@SuppressWarnings({ "SimplifyStreamApiCallChains", "unchecked" })
		@Override
		public <T> T @NonNull [] toArray(T @NonNull [] a) {
			try {
				Constructor<T[]> constructor = (Constructor<T[]>) a.getClass().getConstructor(Integer.class);
				return this.stream().toArray(sz -> {
					try {
						return constructor.newInstance(sz);
					} catch (InstantiationException | InvocationTargetException | IllegalAccessException e) {
						throw new UnsupportedOperationException(e);
					}
				});
			} catch (NoSuchMethodException e) {
				throw new UnsupportedOperationException(e);
			}
		}

		@Override
		public boolean add(S s) {
			throw new UnsupportedOperationException();
		}

		@Override
		public boolean containsAll(@NonNull Collection<?> c) {
			return c.stream().allMatch(this::contains);
		}

		@Override
		public boolean addAll(@NonNull Collection<? extends S> c) {
			throw new UnsupportedOperationException();
		}

		@Override
		public boolean removeAll(@NonNull Collection<?> c) {
			boolean modified = false;
			for (Object o : c) {
				modified |= AbstractBackingCollection.this.remove(o);
			}
			return modified;
		}

		@Override
		public boolean retainAll(@NonNull Collection<?> c) {
			boolean modified = false;
			for  (Object o : this) {
				if (!c.contains(o)) {
					modified |= AbstractBackingCollection.this.remove(o);
				}
			}
			return modified;
		}

		@Override
		public void clear() {
			NestedLookupMap.this.clear();
		}

		@Override
		public @NonNull Iterator<S> iterator() {
			return stream().iterator();
		}

		@Override
		public @NonNull Spliterator<S> spliterator() {
			return stream().spliterator();
		}

		@Override
		public @NonNull Stream<S> stream() {
			Stream<S> backingMapStream = getStreamFromMap(backingMap);

			Stream<S> subMapStream = subMaps.entrySet().stream()
					.map(entry -> Map.entry(entry.getKey(), getStreamFromMap(entry.getValue())))
					.flatMap(entry -> entry.getValue().map(item -> mapItem(entry.getKey(), item)));

			return Stream.concat(backingMapStream, subMapStream);
		}

		abstract @NonNull S mapItem(String key, S item);
		abstract @NonNull Stream<S> getStreamFromMap(Map<String, V> baseMap);
		abstract @NonNull String itemToString(S item);
	}

	private class BackingKeySet extends AbstractBackingCollection<String> implements Set<String> {

		@Override
		public boolean contains(Object o) {
			return NestedLookupMap.this.containsKey(o);
		}

		@Override
		public boolean remove(Object o) {
			return NestedLookupMap.this.remove(o) != null;
		}

		@Override
		@NonNull
		String mapItem(String key, String item) {
			return key + "." + item;
		}

		@Override
		@NonNull
		Stream<String> getStreamFromMap(Map<String, V> baseMap) {
			return baseMap.keySet().stream();
		}

		@Override
		@NonNull
		String itemToString(String item) {
			return item;
		}
	}

	private class BackingEntrySet extends AbstractBackingCollection<Map.Entry<String, V>> implements Set<Map.Entry<String, V>> {

		@Override
		public boolean contains(Object o) {
			if (!(o instanceof Map.Entry<?,?> entry)) {
				return false;
			}
			Object key = entry.getKey();
			if (!NestedLookupMap.this.containsKey(key)) {
				return false;
			}
			Object value = entry.getValue();
			V v = NestedLookupMap.this.get(key);
			if (v == null) {
				return value == null;
			}
			return v.equals(value);
		}

		@Override
		public boolean remove(Object o) {
			if (!(o instanceof Map.Entry<?,?> entry)) {
				return false;
			}
			return NestedLookupMap.this.remove(entry.getKey(), entry.getValue());
		}

		@Override
		@NonNull
		Entry<String, V> mapItem(String key, Entry<String, V> item) {
			return new NullableEntry<>(key + "." + item.getKey(), item.getValue());
		}

		@Override
		@NonNull
		Stream<Entry<String, V>> getStreamFromMap(Map<String, V> baseMap) {
			return baseMap.entrySet().stream();
		}

		@Override
		@NonNull
		String itemToString(Entry<String, V> item) {
			return item.getKey() + "=" + item.getValue();
		}
	}

	private class BackingValueCollection extends AbstractBackingCollection<V> implements Collection<V> {

		@Override
		public boolean contains(Object o) {
			@SuppressWarnings("unchecked")
			V v = (V)o;
			return backingMap.containsValue(v) || subMaps.values().stream().anyMatch(map -> map.containsValue(v));
		}

		@Override
		public boolean remove(Object o) {
			throw new UnsupportedOperationException();
		}

		@Override
		@NonNull
		V mapItem(String key, V item) {
			return item;
		}

		@Override
		@NonNull
		Stream<V> getStreamFromMap(Map<String, V> baseMap) {
			return baseMap.values().stream();
		}

		@Override
		@NonNull
		String itemToString(V item) {
			return item != null ? item.toString() : "null";
		}
	}

	/**
	 * Needed because {@link Map#entry(Object, Object)} does not allow {@code null} values...
	 */
	private record NullableEntry<V>(@NonNull String key, @Nullable V value) implements Map.Entry<String, V>, Serializable {
		@Override
		public @NonNull String getKey() {
			return key;
		}

		@Override
		public @Nullable V getValue() {
			return value;
		}

		@Override
		public @Nullable V setValue(@Nullable V value) {
			throw new UnsupportedOperationException();
		}
	}

	@FunctionalInterface
	private interface MapUpdateFunction<V> {
		@Nullable V apply(@NonNull Map<String, V> targetMap, @NonNull String key, @Nullable V item);
	}
}
