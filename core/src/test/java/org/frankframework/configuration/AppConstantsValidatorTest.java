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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.frankframework.credentialprovider.CredentialFactory;
import org.frankframework.util.AppConstants;

@Isolated
public class AppConstantsValidatorTest {

	private AppConstants appConstants;

	@BeforeEach
	public void setUp() {
		appConstants = AppConstants.getInstance();
	}

	@AfterEach
	public void tearDown() {
		CredentialFactory.reset();
		ApplicationWarnings.removeInstance();
		AppConstants.removeInstance();
	}

	@Test
	public void testDeprecatedJdbcConvertFieldnamesToUppercaseFalseTriggersWarning() {
		// Arrange
		appConstants.setProperty("jdbc.convertFieldnamesToUppercase", "false");

		// Act
		AppConstantsValidator.validate();

		// Assert
		List<String> warnings = ApplicationWarnings.getWarningsList();
		assertEquals(1, warnings.size());
		assertThat(warnings.getFirst(), containsString("jdbc.convertFieldnamesToUppercase"));
		assertThat(warnings.getFirst(), containsString("false"));
	}

	@Test
	public void testDeprecatedJdbcConvertFieldnamesToUppercaseTrueDoesNotTriggerWarning() {
		// Arrange
		appConstants.setProperty("jdbc.convertFieldnamesToUppercase", "true");

		// Act
		AppConstantsValidator.validate();

		// Assert
		Assertions.assertThat(ApplicationWarnings.getWarningsList()).isEmpty();
	}

	@Test
	public void testDeprecatedAdditionalPropertiesFileSuffixTriggersWarningWhenSet() {
		// Arrange
		appConstants.setProperty(AppConstants.ADDITIONAL_PROPERTIES_FILE_SUFFIX_KEY, ".properties");

		// Act
		AppConstantsValidator.validate();

		// Assert
		List<String> warnings = ApplicationWarnings.getWarningsList();
		assertEquals(1, warnings.size());
		assertThat(warnings.getFirst(), containsString(AppConstants.ADDITIONAL_PROPERTIES_FILE_SUFFIX_KEY));
	}

	@Test
	public void testDeprecatedConfigurationsAutoDatabaseClassLoaderTriggersWarningWhenSet() {
		// Arrange
		appConstants.setProperty("configurations.autoDatabaseClassLoader", "someValue");

		// Act
		AppConstantsValidator.validate();

		// Assert
		List<String> warnings = ApplicationWarnings.getWarningsList();
		assertEquals(1, warnings.size());
		assertThat(warnings.getFirst(), containsString("configurations.autoDatabaseClassLoader"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "invalid instance_name", "-invalid", "invalid-"})
	public void testInstanceNameNotMatchingRegex(String instanceName) {
		// Arrange
		appConstants.setProperty("instance.name", instanceName);

		// Act
		// Assert
		assertThrows(IllegalStateException.class, AppConstantsValidator::validate);
	}

	@Test
	public void testInstanceNameMatchingRegex() {
		// Arrange
		appConstants.setProperty("instance.name", "valid-Instance_1234.value");

		// Act
		AppConstantsValidator.validate();

		// Assert
		Assertions.assertThat(ApplicationWarnings.getWarningsList()).isEmpty();
	}


	@Test
	public void testLegacyCredentialFactoryPackageNameTriggersWarning() {
		// Arrange
		CredentialFactory.setProperty(CredentialFactory.CREDENTIAL_FACTORY_KEY, "nl.nn.credentialprovider.SomeFactory");

		// Act
		AppConstantsValidator.validate();

		// Assert
		List<String> warnings = ApplicationWarnings.getWarningsList();
		assertEquals(1, warnings.size());
		assertThat(warnings.getFirst(), containsString("legacy classnames"));
		assertThat(warnings.getFirst(), containsString("nl.nn.credentialprovider."));
	}

	@Test
	public void testNonLegacyCredentialFactoryPackageNameDoesNotTriggerWarning() {
		// Arrange
		CredentialFactory.setProperty(CredentialFactory.CREDENTIAL_FACTORY_KEY, "org.frankframework.credentialprovider.SomeFactory");

		// Act
		AppConstantsValidator.validate();

		// Assert
		Assertions.assertThat(ApplicationWarnings.getWarningsList()).isEmpty();
	}

	@Test
	public void testDeprecationChecksAllDeps() {
		// Arrange
		appConstants.setProperty("jdbc.convertFieldnamesToUppercase", false);
		appConstants.setProperty(AppConstants.ADDITIONAL_PROPERTIES_FILE_SUFFIX_KEY, ".propmap");
		appConstants.setProperty("configurations.autoDatabaseClassLoader", "not-empty");

		CredentialFactory.setProperty(CredentialFactory.CREDENTIAL_FACTORY_KEY, "nl.nn.credentialprovider.PropertyFileCredentialFactory");

		// Act
		AppConstantsValidator.validate();

		// Assert
		List<String> warnings = ApplicationWarnings.getWarningsList();

		Assertions.assertThat(warnings)
				.hasSize(4)
				.contains("DEPRECATED: [configurations.autoDatabaseClassLoader] is set to [not-empty]",
						"DEPRECATED: [ADDITIONAL.PROPERTIES.FILE.SUFFIX] is set to [.propmap]",
						"DEPRECATED: [jdbc.convertFieldnamesToUppercase] is set to [false]"
				).anySatisfy(warning -> Assertions.assertThat(warning).contains("DEPRECATED: legacy classnames from package [" + CredentialFactory.LEGACY_PACKAGE_NAME + "] used for creating CredentialProviders"));
	}

	@Test
	public void testEnforcedConfigWarningValidation() {
		// Arrange
		appConstants.setProperty(ConfigurationWarnings.ENFORCE_WARNINGS_KEY, "xsd.error,oops1,warnings.suppress.xslt.streaming,oops2,SQL_INJECTION_SUPPRESS_KEY");

		// Act
		IllegalStateException illegalStateException = assertThrows(IllegalStateException.class, AppConstantsValidator::validate);

		// Assert
		String message = illegalStateException.getMessage();
		Assertions.assertThat(message).contains("Valid values are:");

		String messageErrorPart =  message.substring(0, message.indexOf("Valid values are"));
		Assertions.assertThat(messageErrorPart)
				.contains("oops1", "oops2")
				.doesNotContain("xsd.error", "warnings.suppress.xslt.streaming", "SQL_INJECTION_SUPPRESS_KEY");
	}
}
