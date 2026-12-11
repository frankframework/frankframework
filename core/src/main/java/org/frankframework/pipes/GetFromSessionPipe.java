/*
   Copyright 2013, 2018, 2020 Nationale-Nederlanden, 2021-2026 WeAreFrank!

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
package org.frankframework.pipes;

import java.io.IOException;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NonNull;

import org.frankframework.core.PipeLineSession;
import org.frankframework.core.PipeRunException;
import org.frankframework.core.PipeRunResult;
import org.frankframework.doc.EnterpriseIntegrationPattern;
import org.frankframework.doc.EnterpriseIntegrationPattern.Type;
import org.frankframework.stream.Message;
import org.frankframework.util.XmlBuilder;

/**
 * Gets the contents of the {@link PipeLineSession pipeLineSession} by a key specified by
 * the <code>{@link #setSessionKey(String) sessionKey}</code> attribute.
 *
 * @author Johan Verrips
 *
 * @see PipeLineSession
 */
@EnterpriseIntegrationPattern(Type.SESSION)
public class GetFromSessionPipe extends FixedForwardPipe {

	private String sessionKey;
	private ValueType type = null;

	@NonNull
	@Override
	public PipeRunResult doPipe(@NonNull Message message, @NonNull PipeLineSession session) throws PipeRunException {
		String key = getSessionKey();
		if(StringUtils.isEmpty(key)) {
			try {
				key = message.asString();
			} catch (IOException e) {
				throw new PipeRunException(this, "cannot open stream", e);
			}
		}

		Object result = session.get(key);
		if (getType() == ValueType.MAP) {
			if (result == null) {
				result = Map.of();
			}
			if (result instanceof Map) {
				//noinspection unchecked
				Map<String, Object> items = (Map<String, Object>) result;
				XmlBuilder itemsXml = new XmlBuilder("items");
				try {
					items.forEach((item,value) -> {
						addItem(item, value, itemsXml);
					});
				} catch (Exception e) {
					Throwable cause = e.getCause();
					throw new PipeRunException(this, "cannot create items XML", cause != null ? cause : e);
				}
				result = itemsXml.asMessage();
			}
		}

		if (result == null) {
			// why is null returned when nothing can be found?
			log.warn("got null value from session under key [{}]", getSessionKey());
		} else {
			log.debug("got [{}] from pipeLineSession under key [{}]", result, getSessionKey());
		}

		return new PipeRunResult(getSuccessForward(), result);
	}

	private static void addItem(String item, Object value, XmlBuilder itemsXml) {
		try {
			XmlBuilder itemXml = new XmlBuilder("item");
			itemXml.addAttribute("name", item);
			if (value instanceof Message msg) {
				itemXml.setValue(msg.asString());
			} else if (value != null) {
				itemXml.setValue(value.toString());
			}
			itemsXml.addSubElement(itemXml);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	/**
	 * Returns the name of the key in the {@link PipeLineSession pipeLineSession} to retrieve the input from.
	 */
	public String getSessionKey() {
		return sessionKey;
	}

	/** Key of the session variable to retrieve the output message from. When left unspecified, the input message is used as the key of the session variable. */
	public void setSessionKey(String sessionKey) {
		this.sessionKey = sessionKey;
	}

	/**
	 * <ul>
	 *     <li>{@code string}: Renders the contents as string.</li>
	 *     <li>
	 *         {@code map}: Converts a {@code Map<<>String, Object>} to an XML string:
	 *         <pre>{@code <items>
	 *  <item name='...'>...</item>
	 *  <item name='...'>...</item>
	 *</items>}</pre>.
	 *     </li>
	 * </ul>
	 * Starting with version 10.4 of the Frank!Framework, it is now easy to get any set of related keys with common prefix from the {@link PipeLineSession} as
	 * a Map by specifying as session-key name everything before the '{@code .}'.
	 *
	 * @ff.default string
	 */
	public void setType(ValueType type) {
		this.type = type;
	}
	public ValueType getType() {
		return type;
	}

	public enum ValueType {
		/** Renders the contents as string */
		STRING,
		/**
		 * Converts a {@code Map<String, Object>} object to an xml-string ({@code <items><item name='...'>...</item><item name='...'>...</item></items>})
		 */
		MAP
	}
}
