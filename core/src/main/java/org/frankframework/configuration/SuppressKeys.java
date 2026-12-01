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
public enum SuppressKeys {

	SQL_INJECTION_SUPPRESS_KEY("sqlInjections"),
	DEPRECATION_SUPPRESS_KEY("deprecated", true),
	DEFAULT_VALUE_SUPPRESS_KEY("defaultvalue", true),
	TRANSACTION_SUPPRESS_KEY("transaction"),
	INTEGRITY_CHECK_SUPPRESS_KEY("integrityCheck", true),
	RESULT_SET_HOLDABILITY("resultSetHoldability", true),
	CONFIGURATION_VALIDATION("configurations.validation", true),
	FLOW_GENERATION_ERROR("flow.generation", true),
	MULTIPASSWORD_KEYSTORE_SUPPRESS_KEY("multiPasswordKeystore", true),
	XSLT_STREAMING_SUPRESS_KEY("xslt.streaming", true),
	XSD_VALIDATION_WARNINGS_SUPPRESS_KEY("xsd.warning", true),
	XSD_VALIDATION_ERROR_SUPPRESS_KEY("xsd.error", true),
	XSD_VALIDATION_FATAL_ERROR_SUPPRESS_KEY("xsd.fatalError", true),
	UNSAFE_ATTRIBUTE_SUPPRESS_KEY("unsafeAttribute", true),
	FILESYSTEM_ROOT_CONTAINMENT("filesystem.rootContainment", true),
	;

	public static final String SUPPRESS_KEY_PREFIX = "warnings.suppress.";
	private final @Getter @NonNull String identifier;
	private final @Getter @NonNull String key;
	private final @Getter boolean allowGlobalSuppression;

	SuppressKeys(@NonNull String identifier) {
		this(identifier, false);
	}

	SuppressKeys(@NonNull String identifier, boolean allowGlobalSuppression) {
		this.identifier = identifier;
		this.key = SUPPRESS_KEY_PREFIX + identifier;
		this.allowGlobalSuppression = allowGlobalSuppression;
	}

	/**
	 * Find SuppressKey for key. Matches case-insensitive on name and suppress-key, and tries a full match on the key, and
	 * a partial match on the key minus the common prefix.
	 *
	 * @return The {@link SuppressKeys} instance matching the {@code identifier}
	 * @throws IllegalArgumentException if there was no match. If there was no match, this means the configuration was invalid. Typos in enforced config-keys may
	 * lead to invalid configurations being accepted.
	 */
	public static @NonNull SuppressKeys valueOfIgnoreCase(String identifier) {
		return stream()
				.filter(suppressKey -> suppressKey.isMatch(identifier))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("[" + identifier + "] is not a valid SuppressKey identifier"));
	}

	public static boolean isInvalid(String identifier) {
		return stream().noneMatch(suppressKey -> suppressKey.isMatch(identifier));
	}

	public static Stream<SuppressKeys> stream() {
		return Arrays.stream(SuppressKeys.values());
	}

	public static List<String> listValidKeys() {
		return stream()
				.map(SuppressKeys::getIdentifier)
				.toList();
	}

	private boolean isMatch(String matchingId) {
		return key.equalsIgnoreCase(matchingId) || name().equalsIgnoreCase(matchingId) || getIdentifier().equalsIgnoreCase(matchingId);
	}
}
