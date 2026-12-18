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

import java.net.URL;
import java.util.Collection;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Properties;

import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NonNull;

import io.fabric8.kubernetes.client.Config;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientBuilder;
import io.fabric8.kubernetes.client.KubernetesClientException;
import lombok.extern.java.Log;

import org.frankframework.credentialprovider.util.Cache;
import org.frankframework.util.Environment;

/**
 * <p>Abstract base class for Kubernetes-backed credential providers. Checks if it's actually running on Kubernetes. If not, will throw
 * an UnsupportedOperationException</p>
 *
 * <p>Handles shared concerns: building and configuring the {@link KubernetesClient},
 * verifying connectivity to the cluster, and validating alias names against the
 * Kubernetes RFC 1123 naming rules (must start and end with an alphanumeric character).
 *
 * <p>Subclasses implement {@link #postInitialize(Properties)} to perform
 * their own startup work after the client is ready, and must provide implementations
 * of {@link #getSecret(CredentialAlias)} and {@link #getConfiguredAliases()}.
 *
 * <p>The following properties are read from {@link CredentialFactory} during initialization:
 * <ul>
 *   <li>{@value #K8_MASTER_URL} — override the Kubernetes API server URL</li>
 *   <li>{@value #K8_USERNAME} — optional username for cluster authentication</li>
 *   <li>{@value #K8_PASSWORD} — optional password for cluster authentication</li>
 *   <li>{@value #K8_NAMESPACE_PROPERTY} — namespace to operate in (defaults to {@value #DEFAULT_NAMESPACE})</li>
 * </ul>
 */
@Log
public abstract class AbstractKubernetesCredentialProvider implements ISecretProvider, AutoCloseable {
	static final String K8_USERNAME = "credentialFactory.kubernetes.username";
	static final String K8_PASSWORD = "credentialFactory.kubernetes.password";
	static final String K8_MASTER_URL = "credentialFactory.kubernetes.masterUrl";
	static final String K8_NAMESPACE_PROPERTY = "credentialFactory.kubernetes.namespace";
	static final String K8_CACHE_TTL_KEY = "credentialFactory.kubernetes.cacheTTL";
	static final String DEFAULT_NAMESPACE = "default";

	static final int DEFAULT_CACHE_TTL_MILLIS = 60_000;

	protected String namespace;
	protected KubernetesClient client;
	protected Cache<String, ISecret, NoSuchElementException> configuredAliases;

	@Override
	public final void initialize() {
		Properties appConstants = CredentialFactory.getProperties();

		// Check if we are running on kubernetes
		if (!Environment.isRunningOnKubernetes()) {
			throw new UnsupportedOperationException("Kubernetes service host is not set. This provider can only be used in a Kubernetes environment.");
		}

		log.info("initializing " + getClass().getSimpleName());

		initializeClientIfNull();
		configureClient(appConstants);
		verifyConnection();

		postInitialize(appConstants);
	}

	private void initializeClientIfNull() {
		if (client == null) { // For testing purposes
			client = new KubernetesClientBuilder()
					.editOrNewConfig()
					.withConnectionTimeout(3_000)
					.withRequestTimeout(3_000)
					.withRequestRetryBackoffLimit(0)
					.endConfig()
					.build();
		}
	}

	private void configureClient(Properties properties) {
		String defaultNamespace = Optional.ofNullable(client.getNamespace()).orElse(DEFAULT_NAMESPACE);
		namespace = properties.getProperty(K8_NAMESPACE_PROPERTY, defaultNamespace);
		int cacheTTL = Integer.parseInt(properties.getProperty(K8_CACHE_TTL_KEY, String.valueOf(DEFAULT_CACHE_TTL_MILLIS)));
		log.fine("Using namespace [%s] and setting secret-cache TTL to [%d] ms".formatted(namespace, cacheTTL));
		configuredAliases = new Cache<>(cacheTTL);

		String k8Username = properties.getProperty(K8_USERNAME, null);
		String k8Passwd = properties.getProperty(K8_PASSWORD, null);
		String k8MasterURL = properties.getProperty(K8_MASTER_URL, null);

		Config config = client.getConfiguration();
		if (k8Username != null) {
			config.setUsername(k8Username);
			log.fine("Overwriting Kubernetes username: " + k8Username);
		}
		if (k8Passwd != null) {
			config.setPassword(k8Passwd);
			log.fine("Overwriting Kubernetes password");
		}
		if (k8MasterURL != null) {
			config.setMasterUrl(k8MasterURL);
			log.info("Overwriting Kubernetes master URL: " + k8MasterURL);
		}
	}

	private void verifyConnection() {
		URL masterUrl = client.getMasterUrl();
		try {
			client.getKubernetesVersion();
			log.info("Connected to K8s cluster: " + masterUrl);
		} catch (Exception e) {
			throw new KubernetesClientException("unable to connect to cluster: " + masterUrl, e);
		}
	}

	protected abstract void postInitialize(Properties properties);

	@Override
	public boolean hasSecret(@NonNull CredentialAlias alias) {
		try {
			getSecret(alias);
			return true;
		} catch (NoSuchElementException e) {
			return false;
		}
	}

	@Override
	public @NonNull Collection<String> getConfiguredAliases() {
		return configuredAliases.keySet();
	}

	/**
	 * A Kubernetes secret name must start and end with an alphanumeric character (RFC 1123).
	 * Allowed characters are already validated by {@link CredentialAlias}, so we only check the boundaries.
	 */
	protected boolean isAliasNameValid(CredentialAlias alias) {
		String name = alias.getName();
		if (StringUtils.isEmpty(name)) {
			return false;
		}
		return Character.isLetterOrDigit(name.charAt(0))
				&& Character.isLetterOrDigit(name.charAt(name.length() - 1));
	}

	protected void warnIfAliasNameInvalid(CredentialAlias alias) {
		if (!isAliasNameValid(alias)) {
			log.warning("A Kubernetes alias must start and end with an alphanumeric character. Given alias: " + alias.getName());
		}
	}

	@Override
	public void close() {
		if (client != null) {
			client.close();
		}
	}

	// For testing purposes
	void setClient(KubernetesClient client) {
		log.info("Setting Kubernetes client to: " + client.getClass().getName());
		this.client = client;
	}
}
