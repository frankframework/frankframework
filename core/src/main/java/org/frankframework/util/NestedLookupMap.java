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

import java.util.Map;
import java.util.stream.Collectors;

import org.apache.commons.lang3.Strings;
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
public class NestedLookupMap<V> extends LinkedCaseInsensitiveMap<@NonNull V> {
	/**
	 * Overridden `get` method to supported dot-separated keys to get values from nested sub-maps.
	 * @param key the key whose associated value is to be returned. A {@code NULL} key always returns value NULL.
	 * @return Value from (nested) map, or {@code NULL}.
	 */
	@Override
	public @Nullable V get(@Nullable Object key) {
		if (!(key instanceof String strKey)) return null;
		if (super.containsKey(key)) {
			return super.get(key);
		}
		String prefix = strKey + ".";
		int prefixLength = prefix.length();
		Map<String, V> result = entrySet().stream()
				.filter(entry -> Strings.CI.startsWith(entry.getKey(), prefix))
				.collect(Collectors.toMap(entry -> entry.getKey().substring(prefixLength), Entry::getValue, (prev, next) -> prev, LinkedCaseInsensitiveMap::new));
		if (result.isEmpty()) return null;
		//noinspection unchecked
		return (V)result;
	}

	@Override
	public @Nullable V put(@NonNull String key, @Nullable V value) {
		// Special case for putting an empty map, if we put an empty map in session we should be able to retrieve it, empty
		// This special case exists specifically to make this test work: org.frankframework.pipes.GetFromSessionPipeTest.retrieveEmptyMapFromSession
		if (!(value instanceof Map<?,?> subMap) || subMap.isEmpty()) {
			// Now we also need to deal with removing empty submap if we now put a dotted-key-value that overlaps with a key previously inserted as empty map... sob
			// This is ugly but fixes test-case NestedLookupMapTest.testPutAndGetWithEmptyMap
			if (key.contains(".")) {
				String[] parts = key.split("\\.", 2);
				String parentKey = parts[0];
				if (super.containsKey(parentKey)) {
					V existingValue = super.get(parentKey);
					if (existingValue instanceof Map<?,?> subMap2 && subMap2.isEmpty()) {
						super.remove(parentKey);
					}
				}
			}
			return super.put(key, value);
		}

		// If there was earlier an empty submap inserted as placeholder that we now try to fill up, then we need to remove that empty submap
		V prev = super.get(key);
		if (prev instanceof Map<?,?> prevMap && prevMap.isEmpty()) {
			super.remove(key);
		}

		String prefix = key + ".";
		//noinspection unchecked
		subMap.forEach((key1, value1) -> super.put(prefix + key1, (V) value1));
		return prev;
	}

	@Override
	public boolean containsKey(@NonNull Object key) {
		if (!(key instanceof String strKey)) return false;
		if (super.containsKey(key)) return true;

		String prefix = strKey + ".";
		// nested-map retrieval; if map contains "nested.key" that we can retrieve as Map with `#get("nested")` then we should also return "true" from `#containsKey("nested")`
		return keySet().stream().anyMatch(k -> Strings.CI.startsWith(k, prefix));
	}
}
