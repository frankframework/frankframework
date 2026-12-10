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

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.util.LinkedCaseInsensitiveMap;

@NullMarked
public class SynchronizedNestedLookupMap<V> extends NestedLookupMap<V> {

	@Override
	public synchronized @Nullable V get(@Nullable Object key) {
		return super.get(key);
	}

	@Override
	public synchronized @Nullable V getOrDefault(Object key, V defaultValue) {
		return super.getOrDefault(key, defaultValue);
	}

	@Override
	public synchronized @Nullable V put(String key, @Nullable V value) {
		return super.put(key, value);
	}

	@Override
	public synchronized void putAll(Map<? extends String, ? extends V> map) {
		super.putAll(map);
	}

	@Override
	public synchronized @Nullable V putIfAbsent(String key, @Nullable V value) {
		return super.putIfAbsent(key, value);
	}

	@Override
	public synchronized boolean remove(Object key, Object value) {
		return super.remove(key, value);
	}

	@Override
	public synchronized boolean replace(String key, V oldValue, V newValue) {
		return super.replace(key, oldValue, newValue);
	}

	@Override
	public synchronized @Nullable V replace(String key, V value) {
		return super.replace(key, value);
	}

	@Override
	public synchronized @Nullable V computeIfAbsent(String key, Function<? super String, ? extends V> mappingFunction) {
		return super.computeIfAbsent(key, mappingFunction);
	}

	@Override
	public synchronized @Nullable V computeIfPresent(String key, BiFunction<? super String, ? super V, ? extends V> remappingFunction) {
		return super.computeIfPresent(key, remappingFunction);
	}

	@Override
	public synchronized V compute(String key, BiFunction<? super String, ? super V, ? extends V> remappingFunction) {
		return super.compute(key, remappingFunction);
	}

	@Override
	public synchronized V merge(String key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
		return super.merge(key, value, remappingFunction);
	}

	@Override
	public synchronized @Nullable V remove(Object key) {
		return super.remove(key);
	}

	@Override
	public synchronized void clear() {
		super.clear();
	}

	@Override
	public synchronized Set<String> keySet() {
		return super.keySet();
	}

	@Override
	public synchronized Collection<V> values() {
		return super.values();
	}

	@Override
	public synchronized Set<Entry<String, V>> entrySet() {
		return super.entrySet();
	}

	@Override
	public synchronized void forEach(BiConsumer<? super String, ? super V> action) {
		super.forEach(action);
	}

	@Override
	public synchronized void replaceAll(BiFunction<? super String, ? super V, ? extends V> function) {
		super.replaceAll(function);
	}

	@Override
	public synchronized LinkedCaseInsensitiveMap<V> clone() {
		return super.clone();
	}

	@Override
	public synchronized boolean equals(@Nullable Object other) {
		return super.equals(other);
	}

	@Override
	public synchronized int hashCode() {
		return super.hashCode();
	}

	@Override
	public synchronized String toString() {
		return super.toString();
	}

	@Override
	public synchronized Locale getLocale() {
		return super.getLocale();
	}

	@Override
	protected String convertKey(String key) {
		return super.convertKey(key);
	}

	@Override
	protected boolean removeEldestEntry(Entry<String, V> eldest) {
		return super.removeEldestEntry(eldest);
	}

	@Override
	public synchronized int size() {
		return super.size();
	}

	@Override
	public synchronized boolean isEmpty() {
		return super.isEmpty();
	}

	@Override
	public synchronized boolean containsKey(Object key) {
		return super.containsKey(key);
	}

	@Override
	public synchronized boolean containsValue(Object value) {
		return super.containsValue(value);
	}
}
