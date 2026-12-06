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
package org.frankframework.credentialprovider;

import java.util.Base64;
import java.util.Map;
import java.util.stream.Collectors;

import org.jspecify.annotations.NonNull;

import io.fabric8.kubernetes.api.model.Secret;
import lombok.extern.java.Log;

/**
 * An {@link ISecret} implementation that reads credential fields from a Kubernetes secret
 * using a dot-separated key prefix derived from the auth alias name.
 *
 * <p>Keys in the Kubernetes secret are expected to follow the convention
 * {@code <alias>.<fieldname>}, for example {@code myalias.username} or {@code myalias.password}.
 * When {@link #getField(String)} is called, the alias prefix is prepended to the field name
 * to form the full key, and the corresponding Base64-encoded value is decoded and returned.
 *
 * <p>Returns {@code null} if the field name is blank or no matching key exists in the secret.
 */
@Log
public class KubernetesDataSecret extends MapSecret {

	KubernetesDataSecret(CredentialAlias alias, Secret secret) {
		super(alias, convertSecretData(alias, secret));
	}

	private static @NonNull Map<String, String> convertSecretData(@NonNull CredentialAlias alias, @NonNull Secret secret) {
		if (secret.getData() == null || secret.getData().isEmpty()) {
			throw new IllegalStateException("no secret data found for alias [" + alias.getName() + "]");
		}

		return secret.getData().entrySet().stream()
				.filter(e -> e.getKey().equals(alias.getName()) || e.getKey().startsWith(alias.getName() + "."))
				.map(e -> Map.entry(e.getKey().replaceFirst("\\.", "/"), new String(Base64.getDecoder().decode(e.getValue()))))
				.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
	}

	@Override
	public String toString() {
		return getClass().getSimpleName() + "@" + Integer.toHexString(hashCode()) +
				" alias [" + getAlias() + "]";
	}
}
