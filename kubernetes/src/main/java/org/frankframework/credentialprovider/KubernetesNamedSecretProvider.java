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

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.NoSuchElementException;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import io.fabric8.kubernetes.api.model.Secret;
import io.fabric8.kubernetes.client.KubernetesClientException;
import lombok.extern.java.Log;

/**
 * Credential provider that resolves auth aliases from a fixed set of named Kubernetes secrets.
 *
 * {@inheritClassDoc}
 *
 * <p>Unlike {@link KubernetesCredentialFactory}, which maps one Kubernetes secret to one alias,
 * this provider expects each configured secret to hold credentials for <em>multiple</em> aliases
 * using a dot-prefixed key convention. For example, a secret containing the keys
 * {@code myalias.username} and {@code myalias.password} exposes the alias {@code myalias}
 * with fields {@code username} and {@code password}.
 *
 * <p>The names of the Kubernetes secrets to read from must be specified via the property
 * {@value #K8_SECRET_NAMES_PROPERTY} as a comma-separated list. Secrets are searched in order;
 * the first secret that contains any key with the requested alias prefix is used.
 *
 * <p>Both individual secrets and the full alias discovery result are cached for
 * {@value AbstractKubernetesCredentialProvider#DEFAULT_CACHE_TTL_MILLIS} ms to limit calls
 * to the Kubernetes API. You can override the cache duration by setting the property
 * {@value AbstractKubernetesCredentialProvider#K8_CACHE_TTL_KEY} (in milliseconds). A value of -1 disables caching.
 * <p>
 * The credentials are cached for 60 seconds to prevent unnecessary calls to the Kubernetes API.
 */
@Log
public class KubernetesNamedSecretProvider extends AbstractKubernetesCredentialProvider {

	static final String K8_SECRET_NAMES_PROPERTY = "credentialFactory.kubernetes.secretNames";

	private final Set<String> configuredSecretNames = new LinkedHashSet<>();

	@Override
	protected void postInitialize(Properties properties) {
		loadConfiguredSecretNames(properties);
		log.info("configured " + configuredSecretNames.size() + " Kubernetes named secret(s) in namespace " + namespace);
	}

	private void loadConfiguredSecretNames(Properties properties) {
		configuredSecretNames.clear();

		String configuredNames = properties.getProperty(K8_SECRET_NAMES_PROPERTY, null);
		if (StringUtils.isBlank(configuredNames)) {
			throw new KubernetesClientException("no Kubernetes secret names configured; property [" + K8_SECRET_NAMES_PROPERTY + "] is empty");
		}

		Set<String> parsedNames = Arrays.stream(configuredNames.split(","))
				.map(String::trim)
				.filter(StringUtils::isNotBlank)
				.collect(Collectors.toCollection(LinkedHashSet::new));

		if (parsedNames.isEmpty()) {
			throw new KubernetesClientException("no Kubernetes secret names configured; property [" + K8_SECRET_NAMES_PROPERTY + "] is empty");
		}

		configuredSecretNames.addAll(parsedNames);
	}

	@Override
	public @NonNull ISecret getSecret(@NonNull CredentialAlias alias) throws NoSuchElementException {
		warnIfAliasNameInvalid(alias);

		final String aliasName = alias.getName();
		for (String configuredSecretName : configuredSecretNames) {
			try {
				return configuredAliases.computeIfAbsentOrExpired(aliasName, e -> {
					return new KubernetesDataSecret(alias, getConfiguredSecretByName(configuredSecretName));
				});
			} catch (NoSuchElementException e) {
				log.fine("alias [" + aliasName + "] not found in configured secret [" + configuredSecretName + "]");
			}
		}

		throw new NoSuchElementException("alias [" + aliasName + "] not found in configured Kubernetes secrets " + configuredSecretNames);
	}

	private Secret getConfiguredSecretByName(String secretName) throws NoSuchElementException {
		Secret secret = readSecretByName(secretName);
		if (secret == null) {
			throw new NoSuchElementException("configured Kubernetes secret [" + secretName + "] not found in namespace [" + namespace + "]");
		}
		if (secret.getData() == null || secret.getData().isEmpty()) {

		}
		return secret;
	}

	@Nullable
	protected synchronized Secret readSecretByName(String secretName) {
		return client.secrets()
				.inNamespace(namespace)
				.withName(secretName)
				.get();
	}
}
