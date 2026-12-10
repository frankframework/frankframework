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
package org.frankframework.core;

import java.time.Instant;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

import org.apache.commons.lang3.NotImplementedException;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.LinkedCaseInsensitiveMap;

import org.frankframework.stream.Message;

public class SynchronizedPipeLineSession extends PipeLineSession {
	public SynchronizedPipeLineSession(Map<String, Object> t) {
		super(t);
	}

	@Override
	public synchronized void setExitState(PipeLine.ExitState state, @Nullable Integer code) {
		super.setExitState(state, code);
	}

	@Override
	public synchronized void setExitState(PipeLineResult pipeLineResult) {
		super.setExitState(pipeLineResult);
	}

	@Override
	public synchronized @Nullable Object put(String key, @Nullable Object value) {
		return super.put(key, value);
	}

	@Override
	public synchronized @Nullable String getMessageId() {
		return super.getMessageId();
	}

	@Override
	public synchronized @Nullable String getCorrelationId() {
		return super.getCorrelationId();
	}

	@Override
	public synchronized Message getMessage(@Nullable String key) {
		return super.getMessage(key);
	}

	@Override
	public synchronized @Nullable Instant getTsReceived() {
		return super.getTsReceived();
	}

	@Override
	public synchronized @Nullable Instant getTsSent() {
		return super.getTsSent();
	}

	@Override
	public synchronized void setSecurityHandler(ISecurityHandler handler) {
		super.setSecurityHandler(handler);
	}

	@Override
	public synchronized ISecurityHandler getSecurityHandler() throws NotImplementedException {
		return super.getSecurityHandler();
	}

	@Override
	public synchronized @Nullable String getString(@Nullable String key) {
		return super.getString(key);
	}

	@Override
	public synchronized @Nullable String get(@Nullable String key, @Nullable String defaultValue) {
		return super.get(key, defaultValue);
	}

	@Override
	public synchronized boolean get(@Nullable String key, boolean defaultValue) {
		return super.get(key, defaultValue);
	}

	@Override
	public synchronized @Nullable Boolean getBoolean(@Nullable String key) {
		return super.getBoolean(key);
	}

	@Override
	public synchronized int get(@Nullable String key, int defaultValue) {
		return super.get(key, defaultValue);
	}

	@Override
	public synchronized @Nullable Integer getInteger(@Nullable String key) {
		return super.getInteger(key);
	}

	@Override
	public synchronized long get(@Nullable String key, long defaultValue) {
		return super.get(key, defaultValue);
	}

	@Override
	public synchronized double get(@Nullable String key, double defaultValue) {
		return super.get(key, defaultValue);
	}

	@Override
	public synchronized void scheduleCloseOnSessionExit(AutoCloseable resource) {
		super.scheduleCloseOnSessionExit(resource);
	}

	@Override
	public synchronized void unscheduleCloseOnSessionExit(AutoCloseable resource) {
		super.unscheduleCloseOnSessionExit(resource);
	}

	@Override
	public synchronized void close() {
		super.close();
	}

	@Override
	public synchronized @Nullable Object get(@Nullable Object key) {
		return super.get(key);
	}

	@Override
	public synchronized boolean containsKey(@NonNull Object key) {
		return super.containsKey(key);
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
	public synchronized boolean containsValue(Object value) {
		return super.containsValue(value);
	}

	@Override
	public synchronized @Nullable Object getOrDefault(Object key, Object defaultValue) {
		return super.getOrDefault(key, defaultValue);
	}

	@Override
	public synchronized void putAll(Map<? extends String, ?> map) {
		super.putAll(map);
	}

	@Override
	public synchronized @Nullable Object putIfAbsent(String key, @Nullable Object value) {
		return super.putIfAbsent(key, value);
	}

	@Override
	public synchronized @Nullable Object computeIfAbsent(String key, Function<? super String, ?> mappingFunction) {
		return super.computeIfAbsent(key, mappingFunction);
	}

	@Override
	public synchronized @Nullable Object remove(Object key) {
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
	public synchronized Collection<Object> values() {
		return super.values();
	}

	@Override
	public synchronized Set<Entry<String, Object>> entrySet() {
		return super.entrySet();
	}

	@Override
	public synchronized void forEach(BiConsumer<? super String, ? super Object> action) {
		super.forEach(action);
	}

	@Override
	public synchronized LinkedCaseInsensitiveMap<Object> clone() {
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
	public synchronized void mergeToParentSession(@Nullable String keysToCopy, @Nullable PipeLineSession parentSession) {
		super.mergeToParentSession(keysToCopy, parentSession);
	}

	@Override
	public synchronized void replaceAll(BiFunction<? super String, ? super Object, ?> function) {
		super.replaceAll(function);
	}

	@Override
	public synchronized boolean remove(Object key, Object value) {
		return super.remove(key, value);
	}

	@Override
	public synchronized boolean replace(String key, Object oldValue, Object newValue) {
		return super.replace(key, oldValue, newValue);
	}

	@Override
	public synchronized @Nullable Object replace(String key, Object value) {
		return super.replace(key, value);
	}

	@Override
	public synchronized Object computeIfPresent(String key, @NotNull BiFunction<? super String, ? super Object, ?> remappingFunction) {
		return super.computeIfPresent(key, remappingFunction);
	}

	@Override
	public synchronized Object compute(String key, @NotNull BiFunction<? super String, ? super Object, ?> remappingFunction) {
		return super.compute(key, remappingFunction);
	}

	@Override
	public synchronized Object merge(String key, @NonNull Object value, @NotNull BiFunction<? super Object, ? super Object, ?> remappingFunction) {
		return super.merge(key, value, remappingFunction);
	}
}
