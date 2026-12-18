/*
   Copyright 2020-2023 WeAreFrank!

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
package org.frankframework.configuration;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.jspecify.annotations.NonNull;

import lombok.Getter;

/**
 * Enumeration class for suppressing configuration warnings.
 *
 * @author alisihab
 *
 */
public enum SuppressKey {

	SQL_INJECTION("sqlInjections"),
	DEPRECATION("deprecated", true),
	DEFAULT_VALUE("defaultvalue", true),
	TRANSACTION("transaction"),
	INTEGRITY_CHECK("integrityCheck", true),
	RESULT_SET_HOLDABILITY("resultSetHoldability", true),
	CONFIGURATION_VALIDATION("configurations.validation", true),
	FLOW_GENERATION_ERROR("flow.generation", true),
	MULTIPASSWORD_KEYSTORE("multiPasswordKeystore", true),
	XSLT_STREAMING("xslt.streaming", true),
	XSD_VALIDATION_WARNINGS("xsd.warning", true),
	XSD_VALIDATION_ERROR("xsd.error", true),
	XSD_VALIDATION_FATAL_ERROR("xsd.fatalError", true),
	UNSAFE_ATTRIBUTE("unsafeAttribute", true),
	FILESYSTEM_ROOT_CONTAINMENT("filesystem.rootContainment", true),
	PIPELINE_DUPLICATE_EXIT("pipeline.duplicateExit", true),
	;

	public static final String SUPPRESS_KEY_PREFIX = "warnings.suppress.";
	private final @Getter @NonNull String identifier;
	private final @Getter @NonNull String key;
	private final @Getter boolean allowGlobalSuppression;

	SuppressKey(@NonNull String identifier) {
		this(identifier, false);
	}

	SuppressKey(@NonNull String identifier, boolean allowGlobalSuppression) {
		this.identifier = identifier;
		this.key = SUPPRESS_KEY_PREFIX + identifier;
		this.allowGlobalSuppression = allowGlobalSuppression;
	}

	/**
	 * Find SuppressKey for key. Matches case-insensitive on name and suppress-key, and tries a full match on the key, and
	 * a partial match on the key minus the common prefix.
	 *
	 * @return The {@link SuppressKey} instance matching the {@code identifier}
	 * @throws IllegalArgumentException if there was no match. If there was no match, this means the configuration was invalid. Typos in enforced config-keys may
	 * lead to invalid configurations being accepted.
	 */
	public static @NonNull SuppressKey valueOfIgnoreCase(String identifier) {
		return stream()
				.filter(suppressKey -> suppressKey.isMatch(identifier))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("[" + identifier + "] is not a valid SuppressKey identifier"));
	}

	public static boolean verifyInvalidIdentifier(String identifier) {
		return stream().noneMatch(suppressKey -> suppressKey.isMatch(identifier));
	}

	public static Stream<SuppressKey> stream() {
		return Arrays.stream(SuppressKey.values());
	}

	public static List<String> listValidKeys() {
		return stream()
				.map(SuppressKey::getIdentifier)
				.toList();
	}

	private boolean isMatch(String matchingId) {
		return key.equalsIgnoreCase(matchingId) || name().equalsIgnoreCase(matchingId) || getIdentifier().equalsIgnoreCase(matchingId);
	}
}
