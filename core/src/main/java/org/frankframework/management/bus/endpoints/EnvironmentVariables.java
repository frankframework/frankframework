/*
   Copyright 2022, 2026 WeAreFrank!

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

import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Stream;

import jakarta.annotation.security.RolesAllowed;

import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.messaging.Message;

import lombok.extern.log4j.Log4j2;

import org.frankframework.configuration.Configuration;
import org.frankframework.management.bus.BusAware;
import org.frankframework.management.bus.BusException;
import org.frankframework.management.bus.BusTopic;
import org.frankframework.management.bus.TopicSelector;
import org.frankframework.management.bus.message.JsonMessage;
import org.frankframework.util.AppConstants;
import org.frankframework.util.ClassUtils;
import org.frankframework.util.Environment;
import org.frankframework.util.StringUtil;

@Log4j2
@BusAware("frank-management-bus")
public class EnvironmentVariables extends BusEndpointBase {
	/** Comma or whitespace separated list of names, the values of which are hidden. */
	public static final String PROPERTIES_HIDE_KEY = "properties.hide";
	/** Regular expression: the value is hidden of every name that contains a match. More can be given as {@code properties.hide.regex.<suffix>}. */
	public static final String PROPERTIES_HIDE_REGEX_KEY = "properties.hide.regex";

	@TopicSelector(BusTopic.ENVIRONMENT)
	@RolesAllowed({"IbisObserver", "IbisDataAdmin", "IbisAdmin", "IbisTester"})
	public Message<String> getEnvironmentVariables(Message<?> message) {
		List<Pattern> namesToHide = getNamesToHidePatterns();

		Map<String, Object> envVars = new HashMap<>();
		Map<String, Object> configVars = new HashMap<>();

		configVars.put("Global", convertPropertiesToMap(AppConstants.getInstance(), namesToHide));
		for(Configuration config : getIbisManager().getConfigurations()) {
			if(config.getClassLoader() != null) {
				configVars.put(config.getName(), convertPropertiesToMap(AppConstants.getInstance(config.getClassLoader()), namesToHide));
			}
		}
		envVars.put("Application Constants", configVars);
		envVars.put("System Properties", convertPropertiesToMap(System.getProperties(), namesToHide));

		try {
			envVars.put("Environment Variables", convertPropertiesToMap(Environment.getEnvironmentVariables(), namesToHide));
		} catch (Throwable t) {
			log.warn("caught Throwable while getting EnvironmentVariables", t);
		}

		return new JsonMessage(envVars);
	}

	/**
	 * Collects the patterns for the names of which the value must be hidden.
	 * <p>
	 * {@value #PROPERTIES_HIDE_KEY} lists exact names. Each of them becomes a pattern that matches that whole name
	 * and nothing else, so that a single collection of patterns decides what is hidden.
	 * </p>
	 * <p>
	 * The names of deployment-injected variables are often not known in advance, so next to those exact names
	 * regular expressions can be given. They are matched against the name only, never against the value, and a
	 * name is hidden as soon as a part of it matches one of them. Besides {@value #PROPERTIES_HIDE_REGEX_KEY}
	 * itself, every property of which the name starts with {@value #PROPERTIES_HIDE_REGEX_KEY} followed by a dot
	 * holds an expression, for instance {@code properties.hide.regex.1} or {@code properties.hide.regex.kubernetes}.
	 * That keeps each expression simple, and lets every properties file add its own without overwriting those of another.
	 * </p>
	 * <p>
	 * An expression that does not compile fails the request. Showing every value because of a typo in the
	 * expression that was meant to hide them is the worse outcome.
	 * </p>
	 */
	private List<Pattern> getNamesToHidePatterns() {
		AppConstants appConstants = AppConstants.getInstance();

		String exactNames = appConstants.getString(PROPERTIES_HIDE_KEY, "");
		Stream<Pattern> exactNamePatterns = Arrays.stream(exactNames.split("[,\\s]+"))
				.filter(StringUtils::isNotEmpty)
				.map(name -> Pattern.compile("^" + Pattern.quote(name) + "$"));

		// AppConstants resolves a property from the environment and the system properties too, but does not list their names.
		Stream<Pattern> regexPatterns = Stream.of(appConstants.stringPropertyNames(), System.getProperties().stringPropertyNames(), System.getenv().keySet())
				.flatMap(Set::stream)
				.filter(name -> name.equals(PROPERTIES_HIDE_REGEX_KEY) || name.startsWith(PROPERTIES_HIDE_REGEX_KEY + "."))
				.distinct()
				.sorted()
				.map(regexPropertyName -> compileRegexProperty(appConstants, regexPropertyName))
				.filter(Objects::nonNull);

		return Stream.concat(exactNamePatterns, regexPatterns).toList();
	}

	private static @Nullable Pattern compileRegexProperty(AppConstants appConstants, String regexPropertyName) {
		String regex = appConstants.getString(regexPropertyName, null);
		if (StringUtils.isBlank(regex)) {
			return null;
		}
		try {
			return Pattern.compile(regex.trim());
		} catch (PatternSyntaxException e) {
			throw new BusException("property [" + regexPropertyName + "] is not a valid regular expression", e);
		}
	}

	private static boolean mustHide(String propName, List<Pattern> namesToHide) {
		return namesToHide.stream().anyMatch(pattern -> pattern.matcher(propName).find());
	}

	private Map<String, Object> convertPropertiesToMap(Properties props, List<Pattern> namesToHide) {
		Enumeration<Object> enumeration = props.keys();

		Map<String, Object> properties = new HashMap<>(props.size());

		while (enumeration.hasMoreElements()) {
			String propName = (String) enumeration.nextElement();
			String propValue;
			try {
				propValue = props.getProperty(propName);
				if (mustHide(propName, namesToHide)) {
					propValue = StringUtil.hide(propValue);
				}
			} catch (Exception | StackOverflowError e) {
				// catch StackOverflowErrors, to enable analysis of cyclic property definitions
				String msg = "cannot get value of property ["+ propName+"]";
				propValue = msg+" ("+ClassUtils.nameOf(e)+"): "+e.getMessage();
				log.warn(msg, e);
			}
			properties.put(propName, propValue);
		}
		return properties;
	}
}
