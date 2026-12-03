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
package org.frankframework.configuration;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;

import lombok.experimental.UtilityClass;
import lombok.extern.log4j.Log4j2;

import org.frankframework.credentialprovider.CredentialFactory;
import org.frankframework.util.AppConstants;
import org.frankframework.util.StringUtil;

/**
 * Contains validation logic for AppConstants properties, including checks for deprecated properties and regex validation for specific properties.
 */
@Log4j2
@UtilityClass
public class AppConstantsValidator {

	private static final String DEPRECATED_PROPERTY_MESSAGE = "DEPRECATED: [%s] is set to [%s]";

	private static final Map<String, Function<String, Boolean>> deprecatedProperties = Map.of(
			"jdbc.convertFieldnamesToUppercase", "false"::equalsIgnoreCase,
			AppConstants.ADDITIONAL_PROPERTIES_FILE_SUFFIX_KEY, StringUtils::isNotEmpty,
			"configurations.autoDatabaseClassLoader", StringUtils::isNotEmpty
	);

	private static final Map<String, Function<String, Boolean>> propertyValidators = Map.of(
			// Validates that the instance name is between 1 and 253 characters, starts and ends with an alphanumeric character, and may contain dots,
			// underscores and hyphens in between
			"instance.name", Pattern.compile("(?=.{1,253}\\.?$)[A-Za-z0-9](?:[A-Za-z0-9.\\-_]*[A-Za-z0-9])?\\.?").asMatchPredicate()::test,
			ConfigurationWarnings.ENFORCE_WARNINGS_KEY, AppConstantsValidator::validateEnforceWarnings
	);

	public static void validate() {
		AppConstants appConstants = AppConstants.getInstance();

		validateAppConstants(appConstants);
		checkForDeprecations(appConstants);
	}

	/**
	 * Validates the properties in AppConstants against predefined validator functions.
	 */
	private static void validateAppConstants(AppConstants appConstants) {
		propertyValidators.forEach((key, validator) -> {
			String propertyValue = appConstants.getProperty(key);

			if (propertyValue != null && !Boolean.TRUE.equals(validator.apply(propertyValue))) {
				String error = String.format("Property [%s] with value [%s] does not match the expected pattern", key, propertyValue);
				log.error(error);

				throw new IllegalStateException(error);
			}
		});
	}

	/**
	 * Checks for deprecated properties and/or values in AppConstants and logs warnings if present
	 */
	private static void checkForDeprecations(AppConstants appConstants) {
		deprecatedProperties.forEach((key, value) -> {
			String deprecatedProperty = appConstants.getProperty(key);

			if (Boolean.TRUE.equals(value.apply(deprecatedProperty))) {
				ApplicationWarnings.add(log, String.format(DEPRECATED_PROPERTY_MESSAGE, key, deprecatedProperty));
			}
		});

		String credentialFactoryClassNames = CredentialFactory.getProperty(CredentialFactory.CREDENTIAL_FACTORY_KEY);
		// Legacy support for old package names; to be removed in Frank!Framework 8.1 or later
		if (StringUtils.isNotEmpty(credentialFactoryClassNames) && credentialFactoryClassNames.contains(CredentialFactory.LEGACY_PACKAGE_NAME)) {
			ApplicationWarnings.add(
					log, "DEPRECATED: legacy classnames from package [" +
							CredentialFactory.LEGACY_PACKAGE_NAME + "] used for creating CredentialProviders, please update to use new classnames starting with [" +
							CredentialFactory.ORG_FRANKFRAMEWORK_PACKAGE_NAME + "]: [" + credentialFactoryClassNames + "]"
			);
		}
	}

	/**
	 * Validates that the enforce-warnings list property only contains known/valid suppress keys.
	 */
	private static Boolean validateEnforceWarnings(String propertyValue) {
		List<String> misMatches = StringUtil.split(propertyValue)
				.stream()
				.filter(SuppressKey::verifyInvalidIdentifier)
				.toList();

		if (misMatches.isEmpty()) {
			return Boolean.TRUE;
		}

		log.error("Following values for property {} are not valid: {}. Valid values are: {}",
				ConfigurationWarnings.ENFORCE_WARNINGS_KEY, misMatches, SuppressKey.listValidKeys());

		return Boolean.FALSE;
	}
}
