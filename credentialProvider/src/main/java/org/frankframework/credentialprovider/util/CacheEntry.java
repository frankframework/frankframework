/*
   Copyright 2022-2026 WeAreFrank!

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
package org.frankframework.credentialprovider.util;

import org.jspecify.annotations.Nullable;

/**
 * A cache entry that holds a value and its expiry time.
 * The value can be null, and the expiry time is represented in milliseconds.
 * <p />
 * When the expiry time is -1, the entry never expires.
 * When the expiry time is 0, the entry is considered expired.
 */
public class CacheEntry<V> {

	private @Nullable V value;
	private long expiry;

	public CacheEntry() {
		expiry = 0L; // make sure it is expired;
	}

	public CacheEntry(@Nullable V value, int timeToLiveMillis) {
		this.value = value;
		expiry = (timeToLiveMillis == -1) ? timeToLiveMillis : System.currentTimeMillis() + timeToLiveMillis;
	}

	public boolean isExpired() {
		return expiry != -1 && System.currentTimeMillis() > expiry;
	}

	public @Nullable V getValue() {
		return value;
	}

	public void update(@Nullable V value, int timeToLiveMillis) {
		this.value = value;
		expiry = timeToLiveMillis == -1 ? -1 : System.currentTimeMillis() + timeToLiveMillis;
	}
}
