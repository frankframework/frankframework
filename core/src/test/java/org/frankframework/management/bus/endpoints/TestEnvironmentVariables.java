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
package org.frankframework.management.bus.endpoints;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.Map;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import tools.jackson.databind.ObjectMapper;

import org.frankframework.management.bus.BusException;
import org.frankframework.management.bus.BusTestBase;
import org.frankframework.management.bus.BusTopic;
import org.frankframework.testutil.SpringRootInitializer;
import org.frankframework.util.AppConstants;

@SpringJUnitConfig(initializers = {SpringRootInitializer.class})
@WithMockUser(roles = { "IbisTester" })
public class TestEnvironmentVariables extends BusTestBase {

	@Test
	public void testEnvironmentVariables() {
		MessageBuilder<String> request = createRequestMessage("NONE", BusTopic.ENVIRONMENT);
		Message<String> jsonResponse = (Message<String>) callSyncGateway(request);

		assertThat(jsonResponse.getPayload(), Matchers.containsString("\"test.property\":\"one2drie\""));
	}

	@Test
	public void environmentVariableListedInPropertiesHideIsMasked() {
		Map.Entry<String, String> envVar = System.getenv().entrySet().stream()
				.filter(entry -> StringUtils.isNotEmpty(entry.getValue()))
				.findFirst()
				.orElse(null);
		assumeTrue(envVar != null, "no environment variable available to hide");

		Object originalPropertiesHide = AppConstants.getInstance().setProperty("properties.hide", envVar.getKey());
		try {
			MessageBuilder<String> request = createRequestMessage("NONE", BusTopic.ENVIRONMENT);
			Message<String> jsonResponse = (Message<String>) callSyncGateway(request);

			Map<String, Object> response = new ObjectMapper().readValue(jsonResponse.getPayload(), Map.class);
			Map<String, Object> environmentVariables = (Map<String, Object>) response.get("Environment Variables");

			assertEquals("*".repeat(envVar.getValue().length()), environmentVariables.get(envVar.getKey()));
		} finally {
			if (originalPropertiesHide == null) {
				AppConstants.getInstance().remove("properties.hide");
			} else {
				AppConstants.getInstance().setProperty("properties.hide", originalPropertiesHide.toString());
			}
		}
	}

	@Test
	public void namesMatchingPropertiesHideRegexAreMasked() throws Exception {
		// 'test.property' is matched by a part of its name, case-insensitively
		Map<String, Object> response = getEnvironmentVariables("properties.hide.regex", "(?i)^TEST\\.prop");
		Map<String, Object> globalConstants = (Map<String, Object>) ((Map<String, Object>) response.get("Application Constants")).get("Global");

		assertEquals("*".repeat("one2drie".length()), globalConstants.get("test.property"));
		// A name the expression does not match keeps its value
		assertEquals(AppConstants.getInstance().getProperty("instance.name"), globalConstants.get("instance.name"));
	}

	@Test
	public void environmentVariableMatchingPropertiesHideRegexIsMasked() throws Exception {
		Map.Entry<String, String> envVar = System.getenv().entrySet().stream()
				.filter(entry -> StringUtils.isNotEmpty(entry.getValue()))
				.findFirst()
				.orElse(null);
		assumeTrue(envVar != null, "no environment variable available to hide");

		Map<String, Object> response = getEnvironmentVariables("properties.hide.regex", "^" + Pattern.quote(envVar.getKey()) + "$");
		Map<String, Object> environmentVariables = (Map<String, Object>) response.get("Environment Variables");

		assertEquals("*".repeat(envVar.getValue().length()), environmentVariables.get(envVar.getKey()));
	}

	@Test
	public void propertiesHideRegexMatchesTheNameAndNotTheValue() throws Exception {
		Map<String, Object> response = getEnvironmentVariables("properties.hide.regex", "one2drie");
		Map<String, Object> globalConstants = (Map<String, Object>) ((Map<String, Object>) response.get("Application Constants")).get("Global");

		assertEquals("one2drie", globalConstants.get("test.property"));
	}

	@Test
	public void namesInPropertiesHideAreStillMatchedExactly() throws Exception {
		// Neither a part of the name, nor a name in which the dot stands for any character, may match
		Map<String, Object> response = getEnvironmentVariables("properties.hide", "test.prop, testXproperty instance.name");
		Map<String, Object> globalConstants = (Map<String, Object>) ((Map<String, Object>) response.get("Application Constants")).get("Global");

		assertEquals("one2drie", globalConstants.get("test.property"));
		String instanceName = AppConstants.getInstance().getProperty("instance.name");
		assertEquals("*".repeat(instanceName.length()), globalConstants.get("instance.name"));
	}

	@Test
	public void everyPropertiesHideRegexWithASuffixIsUsed() throws Exception {
		Object original = AppConstants.getInstance().setProperty("properties.hide.regex.second", "^instance\\.name$");
		try {
			Map<String, Object> response = getEnvironmentVariables("properties.hide.regex.1", "^test\\.property$");
			Map<String, Object> globalConstants = (Map<String, Object>) ((Map<String, Object>) response.get("Application Constants")).get("Global");

			assertEquals("*".repeat("one2drie".length()), globalConstants.get("test.property"));
			String instanceName = AppConstants.getInstance().getProperty("instance.name");
			assertEquals("*".repeat(instanceName.length()), globalConstants.get("instance.name"));
		} finally {
			if (original == null) {
				AppConstants.getInstance().remove("properties.hide.regex.second");
			} else {
				AppConstants.getInstance().setProperty("properties.hide.regex.second", original.toString());
			}
		}
	}

	@Test
	public void invalidPropertiesHideRegexWithASuffixNamesThatProperty() {
		Exception e = assertThrows(Exception.class, () -> getEnvironmentVariables("properties.hide.regex.broken", "(unclosed"));

		assertInstanceOf(BusException.class, e.getCause());
		assertThat(e.getCause().getMessage(), Matchers.containsString("properties.hide.regex.broken"));
	}

	@Test
	public void invalidPropertiesHideRegexFailsTheRequestInsteadOfShowingEverything() {
		Exception e = assertThrows(Exception.class, () -> getEnvironmentVariables("properties.hide.regex", "(unclosed"));

		assertInstanceOf(BusException.class, e.getCause());
		assertThat(e.getCause().getMessage(), Matchers.containsString("properties.hide.regex"));
	}

	private Map<String, Object> getEnvironmentVariables(String property, String value) throws Exception {
		Object original = AppConstants.getInstance().setProperty(property, value);
		try {
			MessageBuilder<String> request = createRequestMessage("NONE", BusTopic.ENVIRONMENT);
			Message<String> jsonResponse = (Message<String>) callSyncGateway(request);
			return new ObjectMapper().readValue(jsonResponse.getPayload(), Map.class);
		} finally {
			if (original == null) {
				AppConstants.getInstance().remove(property);
			} else {
				AppConstants.getInstance().setProperty(property, original.toString());
			}
		}
	}
}
