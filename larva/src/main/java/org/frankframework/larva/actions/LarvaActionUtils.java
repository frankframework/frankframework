/*
   Copyright 2022-2026 WeAreFrank!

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
package org.frankframework.larva.actions;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.apache.commons.lang3.StringUtils;

import org.frankframework.parameters.Parameter;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;

import lombok.extern.log4j.Log4j2;

import org.frankframework.configuration.ConfigurationException;
import org.frankframework.core.PipeLineSession;
import org.frankframework.parameters.IParameter;
import org.frankframework.parameters.ParameterType;
import org.frankframework.stream.FileMessage;
import org.frankframework.stream.Message;
import org.frankframework.util.ClassUtils;
import org.frankframework.util.DomBuilderException;
import org.frankframework.util.EnumUtils;
import org.frankframework.util.StringUtil;
import org.frankframework.util.XmlUtils;

/**
 * Reflection helper to create Larva Actions
 *
 * When a class is created it will attempt to set the name and disable HTTP SSL capabilities by default
 * When setting the bean properties it loops through the available setter methods and looks for a matching property.
 *
 * @author Niels Meijer
 */
@Log4j2
public class LarvaActionUtils {

	public static final String NAME_KEY = ".name";
	public static final String PARAM_KEY = "param";
	public static final String TYPE_KEY = ".type";
	public static final String PATTERN_KEY = ".pattern";
	public static final String VALUE_KEY = ".value";
	public static final String VALUEFILE_ABSOLUTEPATH_KEY = ".valuefile.absolutepath";

	private LarvaActionUtils() {
		// don't construct util class
	}

	public static Properties getSubProperties(Properties properties, String keyBase) {
		if(!keyBase.endsWith("."))
			keyBase +=".";

		Properties filteredProperties = new Properties();
		for(String key: properties.stringPropertyNames()) {
			if(key.startsWith(keyBase)) {
				filteredProperties.put(key.substring(keyBase.length()), properties.get(key));
			}
		}

		return filteredProperties;
	}

	/**
	 * Create a Map for a specific property based on other properties that are
	 * the same except for a .param1.name, .param1.value or .param1.valuefile
	 * suffix.  The property with the .name suffix specifies the key for the
	 * Map, the property with the value suffix specifies the value for the Map.
	 * A property with a the .valuefile suffix can be used as an alternative
	 * for a property with a .value suffix to specify the file to read the
	 * value for the Map from. More than one param can be specified by using
	 * param2, param3 etc.
	 *
	 * @param properties Properties object from which to create the map
	 * @param session   PipeLineSession from which to resolve parameter values
	 * @return A map with parameters
	 */
	public static Map<String, IParameter> createParametersMapFromParamProperties(Properties properties, PipeLineSession session) {
		Map<String, IParameter> result = new HashMap<>();
		int i = 1;
		while (true) {
			String name = properties.getProperty(PARAM_KEY + i + NAME_KEY);
			if (name == null) {
				break;
			}
			String type = properties.getProperty(PARAM_KEY + i + TYPE_KEY);
			Object value = getParamValue(properties, i, type, name);
			String pattern = properties.getProperty(PARAM_KEY + i + PATTERN_KEY);
			if (value == null && pattern == null) {
				throw new IllegalArgumentException("Property '" + PARAM_KEY + i + " doesn't have a value or pattern");
			}

			try {
				ParameterType paramType = StringUtils.isBlank(type) ? ParameterType.STRING : EnumUtils.parse(ParameterType.class, type);
				IParameter parameter = ClassUtils.newInstance(paramType.getTypeClass());

				// We need this to support some parameter-types like Binary, which we need to insert BLOB data from a Larva scenario
				if (parameter instanceof Parameter p && p.getType() != paramType) {
					p.setType(paramType);
				}
				parameter.setName(name);
				parameter.setPattern(pattern);

				if (value != null) {
					parameter.setSessionKey(name);
					session.put(name, value);
				}

				parameter.configure();
				result.put(name, parameter);
			} catch (ReflectiveOperationException | SecurityException | ConfigurationException e) {
				throw new IllegalArgumentException("Parameter '" + name + "' could not be configured");
			}
			i++;
		}
		return result;
	}

	/**
	 * Create a Map for a specific property based on other properties that are
	 * the same except for a .param1.name, .param1.value or .param1.valuefile
	 * suffix.  The property with the .name suffix specifies the key for the
	 * Map, the property with the value suffix specifies the value for the Map.
	 * A property with a the .valuefile suffix can be used as an alternative
	 * for a property with a .value suffix to specify the file to read the
	 * value for the Map from. More than one param can be specified by using
	 * param2, param3 etc.
	 *
	 * @param properties Properties from which to extract the parameters
	 * @return A map with parameters
	 */
	// Merge this with LarvaActionUtils#createParametersMapFromParamProperties(Properties, PipeLineSession)
	public static Map<String, Object> createParametersMapFromParamProperties(Properties properties) {
		Map<String, Object> result = new HashMap<>();
		int i = 1;
		while (true) {
			String name = properties.getProperty(PARAM_KEY + i + NAME_KEY);
			if (name == null) {
				break;
			}
			String type = properties.getProperty(PARAM_KEY + i + TYPE_KEY);
			Object value = getParamValue(properties, i, type, name);
			if (value == null) {
				throw new IllegalArgumentException("Property '" + PARAM_KEY + i + ".value' or '" + PARAM_KEY + i + ".valuefile' not found while property '" + PARAM_KEY + i + ".name' exist");
			} else {
				result.put(name, value);
				log.debug("Add param with name [{}] and value [{}] for property '" + "'", name, value);
			}
			i++;
		}
		return result;
	}

	@NonNull
	private static Message getPropertyValue(Properties properties, int i) {
		String propertyValue = properties.getProperty(PARAM_KEY + i + VALUE_KEY);

		if (propertyValue != null) {
			return new Message(propertyValue);
		}

		String filename = properties.getProperty(PARAM_KEY + i + VALUEFILE_ABSOLUTEPATH_KEY);
		if (filename != null) {
			File file = new File(filename);
			if (!file.exists()) {
				throw new IllegalArgumentException("file ["+filename+"] not found");
			}
			return new FileMessage(file);
		} else {
			String inputStreamFilename = properties.getProperty(PARAM_KEY + i + ".valuefileinputstream.absolutepath");
			if (inputStreamFilename != null) {
				throw new IllegalArgumentException("'valuefileinputstream' is no longer supported, use 'valuefile' instead");
			}
		}

		return Message.nullMessage();
	}

	private static Document createDocument(String name, Message value) {
		if (value.isEmpty()) throw new IllegalArgumentException("Could not build node for parameter '" + name + "' no value provided");

		try {
			return XmlUtils.buildDomDocument(value.asInputSource(), true);
		} catch (DomBuilderException | IOException e) {
			throw new IllegalArgumentException("Could not build node for parameter '" + name + "' with value: " + value, e);
		}
	}

	// Returns an Element, List, Map or Message.
	@Nullable
	private static Object getParamValue(Properties properties, int i, String type, String name) {
		Message value = getPropertyValue(properties, i);

		if ("node".equalsIgnoreCase(type)) {
			return createDocument(name, value).getDocumentElement();
		} else if ("domdoc".equalsIgnoreCase(type)) {
			return createDocument(name, value);
		} else if ("list".equalsIgnoreCase(type)) {
			try {
				return StringUtil.split(value.asString());
			} catch (IOException e) {
				throw new IllegalArgumentException("Could not read value of property '" + name + "'", e);
			}
		} else if ("map".equalsIgnoreCase(type)) {
			List<String> parts;
			try {
				parts = StringUtil.split(value.asString());
			} catch (IOException e) {
				throw new IllegalArgumentException("Could not read value of property '" + name + "'", e);
			}

			Map<String, String> map = new LinkedHashMap<>();

			for (String part : parts) {
				String[] splitted = part.split("=", 2);
				if (splitted.length==2) {
					map.put(splitted[0].strip(), splitted[1].strip());
				} else {
					map.put(splitted[0].strip(), "");
				}
			}
			return map;
		}

		// We must return null when nothing is found
		return Message.isNull(value) ? null : value;
	}
}
