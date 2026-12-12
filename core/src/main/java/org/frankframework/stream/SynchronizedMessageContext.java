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
package org.frankframework.stream;

import java.io.Serializable;
import java.nio.charset.Charset;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.MimeType;

public class SynchronizedMessageContext extends MessageContext {
	public SynchronizedMessageContext(@NonNull MessageContext base) {
		super(base);
	}

	@Override
	public synchronized MessageContext withAllFrom(@Nullable Map<String, Serializable> base) {
		return super.withAllFrom(base);
	}

	@Override
	public synchronized void putAll(@Nullable Map<String, Serializable> base) {
		super.putAll(base);
	}

	@Override
	public synchronized void put(@NonNull String key, @Nullable Serializable value) {
		super.put(key, value);
	}

	@Override
	@Nullable Serializable remove(@NonNull String key) {
		return super.remove(key);
	}

	@Override
	public synchronized @Nullable Serializable getRawValue(@NonNull String key) {
		return super.getRawValue(key);
	}

	@Override
	public synchronized @NonNull <T extends Serializable> T getOrDefault(@NonNull String key, @NonNull T defaultValue) {
		return super.getOrDefault(key, defaultValue);
	}

	@Override
	public synchronized Map<String, Serializable> getAll() {
		return super.getAll();
	}

	@Override
	public synchronized boolean containsKey(@NonNull String key) {
		return super.containsKey(key);
	}

	@Override
	public synchronized boolean isEmpty() {
		return super.isEmpty();
	}

	@Override
	public synchronized Set<Map.Entry<String, Serializable>> entrySet() {
		return super.entrySet();
	}

	@Override
	public synchronized MessageContext withCharset(@Nullable String charset) {
		return super.withCharset(charset);
	}

	@Override
	public synchronized MessageContext withCharset(@Nullable Charset charset) {
		return super.withCharset(charset);
	}

	@Override
	public synchronized MessageContext withMimeType(@NonNull String mimeType) {
		return super.withMimeType(mimeType);
	}

	@Override
	public synchronized MessageContext withMimeType(@NonNull MimeType mimeType) {
		return super.withMimeType(mimeType);
	}

	@Override
	public synchronized MimeType getMimeType() {
		return super.getMimeType();
	}

	@Override
	public synchronized MessageContext withSize(long size) {
		return super.withSize(size);
	}

	@Override
	public synchronized MessageContext withoutSize() {
		return super.withoutSize();
	}

	@Override
	public synchronized MessageContext withModificationTime(long time) {
		return super.withModificationTime(time);
	}

	@Override
	public synchronized MessageContext withModificationTime(@Nullable Date time) {
		return super.withModificationTime(time);
	}

	@Override
	public synchronized MessageContext withModificationTime(@Nullable Instant time) {
		return super.withModificationTime(time);
	}

	@Override
	public synchronized MessageContext withName(@Nullable String name) {
		return super.withName(name);
	}

	@Override
	public synchronized MessageContext withLocation(@Nullable String location) {
		return super.withLocation(location);
	}

	@Override
	public synchronized MessageContext with(@NonNull String name, @Nullable Serializable value) {
		return super.with(name, value);
	}
}
