/*
Copyright 2021-2026 WeAreFrank!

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

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationContext;
import org.springframework.lang.Contract;

import lombok.Getter;

import org.frankframework.core.Adapter;
import org.frankframework.core.HasApplicationContext;
import org.frankframework.core.NameAware;
import org.frankframework.util.AppConstants;
import org.frankframework.util.ClassUtils;

/**
 * If the source implements {@link NameAware} it uses that as prefix, else it will use the ClassName.
 * See {@link ClassUtils#nameOf(Object)}.
 */
public class ConfigurationWarnings extends AbstractApplicationWarnings {

	public static final String ENFORCE_WARNINGS_KEY = "warnings.enforce";

	private static final AppConstants appConstants = AppConstants.getInstance();
	private static @Nullable Set<SuppressKeys> enforcedConfigWarnings;

	private static @NonNull Set<SuppressKeys> getEnforcedConfigWarnings() {
		// Lazy-loading, so it doesn't interfere with startup validations
		if (enforcedConfigWarnings == null) {
			enforcedConfigWarnings = appConstants.getListProperty(ENFORCE_WARNINGS_KEY)
					.stream()
					.map(SuppressKeys::valueOfIgnoreCase)
					.collect(Collectors.toSet());
		}
		return enforcedConfigWarnings;
	}

	/**
	 * Add a ConfigurationWarning.
	 */
	public static void add(@NonNull HasApplicationContext source, @NonNull String message) {
		add(source, LogManager.getLogger(source.getClass()), message, (Throwable) null);
	}

	/**
	 * Add a ConfigurationWarning.
	 */
	public static void add(@Nullable HasApplicationContext source, @NonNull Logger log, @NonNull String message) {
		add(source, log, message, (Throwable) null);
	}

	/**
	 * Add a ConfigurationWarning (optionally with NameAware prefix) and log the exception stack
	 */
	public static void add(@Nullable HasApplicationContext source, @NonNull Logger log, @NonNull String message, @Nullable Throwable t) {
		ConfigurationWarnings instance = getInstance(source);
		if(instance != null) {
			instance.doAdd(source, log, message, t);
		} else {
			ApplicationWarnings.add(log, message, t);
		}
	}

	/**
	 * Add a (globally-)suppressible ConfigurationWarning (optionally with NameAware prefix).
	 */
	public static void add(@Nullable HasApplicationContext source, @NonNull Logger log, @NonNull String message, @NonNull SuppressKeys suppressionKey) {
		add(source, log, message, suppressionKey, findAdapter(source));
	}

	/**
	 * Add a suppressible ConfigurationWarning (optionally with NameAware prefix).
	 */
	private static void add(@Nullable HasApplicationContext source, @NonNull Logger log, @NonNull String message, @NonNull SuppressKeys suppressionKey, @Nullable String adapterName) {
		ConfigurationWarnings instance = getInstance(source); // We could call two statics, this prevents a double getInstance(..) lookup.
		if(instance != null) {
			instance.add((Object) source, log, message, suppressionKey, adapterName);
		} else {
			ApplicationWarnings.add(log, message);
		}
	}

	private static @Nullable String findAdapter(@Nullable HasApplicationContext source) {
		if (source == null) {
			return null;
		}
		return findAdapter(source.getApplicationContext());
	}

	private static @Nullable String findAdapter(@Nullable ApplicationContext source) {
		if (source == null) {
			return null;
		}
		if (source instanceof Adapter adapter) {
			return adapter.getName();
		}
		return findAdapter(source.getParent());
	}

	// Helper method to retrieve ConfigurationWarnings from the Configuration Context
	@Contract("null -> null")
	private static @Nullable ConfigurationWarnings getInstance(@Nullable HasApplicationContext source) {
		if (source == null) {
			IllegalArgumentException e = new IllegalArgumentException("no source provided");
			LogManager.getLogger(ConfigurationWarnings.class).warn("Unable to log notification in it's proper context", e);
			return null;
		}

		ApplicationContext applicationContext = source.getApplicationContext();
		if (applicationContext == null) {
			IllegalArgumentException e = new IllegalArgumentException("ApplicationContext may not be NULL");
			LogManager.getLogger(ConfigurationWarnings.class).warn("Unable to retrieve ApplicationContext from source [{}]", source, e);
			return null;
		}

		return applicationContext.getBean("configurationWarnings", ConfigurationWarnings.class);
	}

	private final @Getter @NonNull Set<SuppressKeys> foundEnforcedConfigWarnings = EnumSet.noneOf(SuppressKeys.class);

	private boolean doIsSuppressed(@NonNull SuppressKeys key, @Nullable String adapterName) {
		return isSuppressed(key) || adapterName != null && getAppConstants().getBoolean(key.getKey() + "." + adapterName, false); // or warning is suppressed for this adapter only.
	}

	public boolean isSuppressed(@NonNull SuppressKeys key) {
		if(key == SuppressKeys.SQL_INJECTION_SUPPRESS_KEY) {
			return "true".equals(System.getProperty(SuppressKeys.SQL_INJECTION_SUPPRESS_KEY.getKey()));
		}

		return key.isAllowGlobalSuppression() && getAppConstants().getBoolean(key.getKey(), false); // warning is suppressed globally, for all adapters
	}

	public static boolean isSuppressed(@NonNull SuppressKeys key, @Nullable Adapter adapter) {
		ConfigurationWarnings instance = getInstance(adapter);
		if (instance == null) {
			throw new IllegalArgumentException("ConfigurationWarnings not initialized");
		}

		return instance.doIsSuppressed(key, adapter.getName());
	}

	public void add(@Nullable Object source, @NonNull Logger log, String message, @NonNull SuppressKeys suppressionKey, @Nullable String adapterName) {
		if (doIsSuppressed(suppressionKey, adapterName)) {
			return;
		}

		if (getEnforcedConfigWarnings().contains(suppressionKey)) {
			foundEnforcedConfigWarnings.add(suppressionKey);
		}

		// provide suppression hint as info
		String hint = null;
		if(log.isInfoEnabled()) {
			if(adapterName != null) {
				hint = ". This warning can be suppressed by setting the property '"+suppressionKey.getKey()+"."+adapterName+"=true'";
				if(suppressionKey.isAllowGlobalSuppression()) {
					hint += ", or globally by setting the property '"+suppressionKey.getKey()+"=true'";
				}
			} else if(suppressionKey.isAllowGlobalSuppression()) {
				hint = ". This warning can be suppressed globally by setting the property '"+suppressionKey.getKey()+"=true'";
			}
		}

		doAdd(source, log, message, hint);
	}
}
