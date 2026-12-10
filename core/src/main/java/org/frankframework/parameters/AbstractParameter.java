/*
   Copyright 2013, 2016, 2019, 2020 Nationale-Nederlanden, 2021-2026 WeAreFrank!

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
package org.frankframework.parameters;

import static org.frankframework.util.StringUtil.hide;

import java.io.IOException;
import java.io.Serializable;
import java.security.Principal;
import java.text.DateFormat;
import java.text.MessageFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import javax.xml.transform.Source;
import javax.xml.transform.TransformerConfigurationException;
import javax.xml.transform.TransformerException;

import org.apache.commons.lang3.NotImplementedException;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.util.MimeType;
import org.w3c.dom.Document;
import org.xml.sax.SAXException;

import com.jayway.jsonpath.JsonPath;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;

import org.frankframework.configuration.ConfigurationException;
import org.frankframework.configuration.util.ConfigurationUtils;
import org.frankframework.core.IConfigurable;
import org.frankframework.core.IWithParameters;
import org.frankframework.core.ParameterException;
import org.frankframework.core.PipeLineSession;
import org.frankframework.doc.DocumentedEnum;
import org.frankframework.doc.EnumLabel;
import org.frankframework.documentbuilder.ArrayBuilder;
import org.frankframework.documentbuilder.INodeBuilder;
import org.frankframework.documentbuilder.JsonDocumentBuilder;
import org.frankframework.documentbuilder.ObjectBuilder;
import org.frankframework.documentbuilder.XmlDocumentBuilder;
import org.frankframework.jdbc.StoredProcedureQuerySender;
import org.frankframework.json.JsonException;
import org.frankframework.json.JsonPathNotFoundException;
import org.frankframework.json.JsonUtil;
import org.frankframework.pipes.PutSystemDateInSession;
import org.frankframework.stream.Message;
import org.frankframework.stream.MessageBuilder;
import org.frankframework.stream.MessageContext;
import org.frankframework.util.CredentialFactory;
import org.frankframework.util.DateFormatUtils;
import org.frankframework.util.EnumUtils;
import org.frankframework.util.Misc;
import org.frankframework.util.StringUtil;
import org.frankframework.util.TimeProvider;
import org.frankframework.util.TransformerPool;
import org.frankframework.util.TransformerPool.OutputType;
import org.frankframework.util.UUIDUtil;
import org.frankframework.util.XmlBuilder;
import org.frankframework.util.XmlUtils;

/**
 * Generic parameter definition.
 *
 * <p>
 * A parameter resembles an attribute. However, while attributes get their value at configuration-time,
 * parameters get their value at the time of processing the message. Value can be retrieved from the message itself,
 * a fixed value, or from the pipelineSession.
 * </p>
 * The value can also be retrieved from the MessageContext of the original Message, or from a Message that was stored in the PipeLineSession (such as the {@code originalMessage}).
 * <p>
 * If this does not result in a value (or if neither of these is specified), a default value can be specified.
 * </p>
 * <p>
*  As of version 10.4 of the Frank!Framework, if the {@link PipeLineSession} or {@link Message} context contain values that share a common prefix ending with a '{@code .}', such as the session keys {@code HttpHeaders.Accept-Encoding},
 *  {@code HttpHeaders.Content-Length}, {@code HttpHeaders.Content-Type} etc, you can treat them like a single value with the key {@code HttpHeaders} that returns a {@code Map}
 *  with the keys {@code Accept-Encoding}, {@code Content-Length}, {@code Content-Type} etc.
 *  <br/>
 *  If the parameter is of type {@link ParameterType#JSON}, then the map will be returned as a JSON object. Otherwise, the map will be returned as XML.
 * </p>
 * <p>
 * If an XPathExpression, XSLT stylesheet or JSONPathExpression is specified, it will be applied to the message, the value retrieved
 * from the pipelineSession or the fixed value specified. If the transformation produces no output, the default value
 * of the parameter is taken if provided.
 * </p>
 * Examples:
 * <pre><code>
 * stored under SessionKey 'TransportInfo':
 *  &lt;transportinfo&gt;
 *   &lt;to&gt;***@zonnet.nl&lt;/to&gt;
 *   &lt;to&gt;***@zonnet.nl&lt;/to&gt;
 *   &lt;cc&gt;***@zonnet.nl&lt;/cc&gt;
 *  &lt;/transportinfo&gt;
 *
 * to obtain all 'to' addressees as a parameter:
 * sessionKey="TransportInfo"
 * xpathExpression="transportinfo/to"
 * type="xml"
 *
 * Result:
 *   &lt;to&gt;***@zonnet.nl&lt;/to&gt;
 *   &lt;to&gt;***@zonnet.nl&lt;/to&gt;
 * </code></pre>
 *
 * N.B. to obtain a fixed value: a non-existing 'dummy' <code>sessionKey</code> in combination with the fixed value in <code>defaultValue</code> is used traditionally.
 * The current version of parameter supports the {@code value} attribute, that is sufficient to set a fixed value.
 * @author Gerrit van Brakel
 * @ff.parameters Parameters themselves can have parameters too, for instance if an XSLT transformation is used, that transformation can have parameters.
 */
@SuppressWarnings("removal")
@Log4j2
public abstract class AbstractParameter<T> implements IConfigurable, IWithParameters, IParameter {
	public static final String CONTEXT_KEY_WILDCARD = "*";
	private final @Getter ClassLoader configurationClassLoader = Thread.currentThread().getContextClassLoader();
	private @Nullable @Getter @Setter ApplicationContext applicationContext;

	public static final String FIXEDUID ="0a1b234c--56de7fa8_9012345678b_-9cd0";
	public static final String FIXEDHOSTNAME ="MYHOST000012345";

	private String name = null;
	private @Getter ParameterType type = ParameterType.STRING;
	private @Nullable @Getter String sessionKey = null;
	private @Nullable @Getter String sessionKeyXPath = null;
	private @Nullable @Getter String sessionKeyJPath = null;
	private @Nullable JsonPath sessionKeyJsonPath = null;
	private @Nullable @Getter String contextKey = null;
	private @Nullable @Getter String xpathExpression = null;
	private @Nullable @Getter String jsonPathExpression = null;
	private @Nullable JsonPath jsonPath = null;
	private @Nullable @Getter String namespaceDefs = null;
	private @Nullable @Getter String styleSheetName = null;
	private @Nullable @Getter String pattern = null;
	private @Nullable @Getter String authAlias;
	private @Nullable @Getter String username;
	private @Nullable @Getter String password;
	private @Getter boolean ignoreUnresolvablePatternElements = false;
	private @Nullable @Getter String defaultValue = null;
	private @Nullable @Getter String defaultValueMethods = "defaultValue";
	private @Nullable @Getter String value = null;
	private @Getter int maxLength = -1;
	private @Getter boolean hidden = false;
	private @Getter boolean removeNamespaces=false;
	private @Getter int xsltVersion = 0; // set to 0 for auto-detect.

	private @Getter OutputType xpathResultType = OutputType.TEXT;

	private @Nullable TransformerPool transformerPool = null;
	private @Nullable TransformerPool tpDynamicSessionKey = null;
	protected @NonNull ParameterList paramList = new ParameterList();
	private boolean configured = false;
	private @Nullable CredentialFactory cf;

	private @Nullable List<DefaultValueMethods> defaultValueMethodsList;

	@Getter
	private ParameterMode mode = ParameterMode.INPUT;

	public enum ParameterMode {
		INPUT, OUTPUT, INOUT
	}

	public enum DefaultValueMethods implements DocumentedEnum {
		@EnumLabel("defaultValue")	DEFAULTVALUE,
		@EnumLabel("sessionKey")	SESSIONKEY,
		@EnumLabel("pattern")		PATTERN,
		@EnumLabel("value")			VALUE,
		@EnumLabel("input") 		INPUT;
	}

	@Override
	public void addParameter(IParameter p) {
		paramList.add(p);
	}

	@Override
	public @NonNull ParameterList getParameterList() {
		return paramList;
	}

	@Override
	public void configure() throws ConfigurationException {
		if (StringUtils.isNotEmpty(getSessionKey()) && StringUtils.isNotEmpty(getSessionKeyXPath())) {
			throw new ConfigurationException("Parameter ["+getName()+"] cannot have both sessionKey and sessionKeyXPath specified");
		}
		if (StringUtils.isNotEmpty(getXpathExpression()) && StringUtils.isNotEmpty(getJsonPathExpression())) {
			throw new ConfigurationException("Parameter [" +getName()+"] cannot have both xpathExpression and jpathExpression");
		}
		paramList.configure();
		if (StringUtils.isNotEmpty(getXpathExpression()) || StringUtils.isNotEmpty(styleSheetName)) {
			transformerPool = TransformerPool.configureTransformer0(this, getNamespaceDefs(), getXpathExpression(), getStyleSheetName(), getXpathResultType(), false, paramList, getXsltVersion());
		} else {
			if (StringUtils.isEmpty(getPattern()) && !paramList.isEmpty()) {
				throw new ConfigurationException("Parameter [" + getName() + "] can only have parameters itself if a styleSheetName, xpathExpression or pattern is specified");
			}
		}
		if (StringUtils.isNotEmpty(getSessionKeyXPath())) {
			try {
				tpDynamicSessionKey = TransformerPool.getXPathTransformerPool(getNamespaceDefs(), getSessionKeyXPath(), OutputType.TEXT, false, null);
			} catch (TransformerConfigurationException e) {
				throw new ConfigurationException("Cannot create TransformerPool for XPath expression ["+getSessionKeyXPath()+"]", e);
			}
		}
		if (getType() == null) {
			log.debug("parameter [{}] has no type. Setting the type to [{}]", this::getName, ()->ParameterType.STRING);
			setType(ParameterType.STRING);
		}
		jsonPath = JsonUtil.compileJsonPath(jsonPathExpression);
		sessionKeyJsonPath = JsonUtil.compileJsonPath(sessionKeyJPath);

		configured = true;

		if (StringUtils.isNotEmpty(getAuthAlias()) || StringUtils.isNotEmpty(getUsername()) || StringUtils.isNotEmpty(getPassword())) {
			cf=new CredentialFactory(getAuthAlias(), getUsername(), getPassword());
		}
	}

	private List<DefaultValueMethods> getDefaultValueMethodsList() {
		if (defaultValueMethodsList == null) {
			defaultValueMethodsList = StringUtil.splitToStream(getDefaultValueMethods(), ", ")
					.map(token -> EnumUtils.parse(DefaultValueMethods.class, token))
					.collect(Collectors.toList());
		}
		return defaultValueMethodsList;
	}

	private Document transformToDocument(Source xmlSource, ParameterValueList pvl) throws TransformerException, IOException {
		return getTransformerPool().transformToDocument(xmlSource, pvl == null ? null : pvl.getValueMap());
	}

	/**
	 * if this returns true, then the input value must be repeatable, as it might be used multiple times.
	 */
	@Override
	public boolean requiresInputValueForResolution() {
		if (tpDynamicSessionKey != null || sessionKeyJPath != null) { // tpDynamicSessionKey or sessionKeyJPath are applied to the input message to retrieve the session key
			return true;
		}
		return StringUtils.isEmpty(getContextKey()) &&
				(StringUtils.isEmpty(getSessionKey()) && StringUtils.isEmpty(getValue()) && StringUtils.isEmpty(getPattern())
						|| getDefaultValueMethodsList().contains(DefaultValueMethods.INPUT)
				);
	}

	@Override
	public boolean consumesSessionVariable(String sessionKey) {
		return StringUtils.isEmpty(getContextKey()) && (
				sessionKey.equals(getSessionKey()) || getPattern() != null && getPattern().contains("{" + sessionKey + "}") || getParameterList().consumesSessionVariable(sessionKey)
		);
	}

	/**
	 * Determines the raw value
	 */
	@Override
	public ParameterValue getValue(Message message, PipeLineSession session) throws ParameterException {
		return new ParameterValue(this, getValue(null, message, session, false));
	}

	/**
	 * Determines the raw value, used by {@link ParameterValueList}.
	 */
	@Override // should be package private imo
	@SuppressWarnings("deprecation")
	@Nullable
	public Object getValue(@Nullable ParameterValueList alreadyResolvedParameters, Message message, PipeLineSession session, boolean namespaceAware) throws ParameterException {
		Object result = null;
		log.debug("Calculating value for Parameter [{}]", this::getName);
		if (!configured) {
			throw new ParameterException(this, "Parameter ["+getName()+"] not configured");
		}

		String requestedSessionKey;
		if (tpDynamicSessionKey != null) {
			try {
				requestedSessionKey = tpDynamicSessionKey.transformToString(message);
			} catch (Exception e) {
				throw new ParameterException(this, "SessionKey for parameter [" + getName() + "] exception on XML transformation to get name", e);
			}
		} else if (sessionKeyJsonPath != null) {
			try {
				requestedSessionKey = JsonUtil.evaluateJsonPathToSingleValue(sessionKeyJsonPath, message);
			} catch (JsonException e) {
				throw new ParameterException(this, "SessionKey for parameter [" + getName() + "] exception on JSON Path Evaluation to get name", e);
			}
		} else {
			requestedSessionKey = getSessionKey();
		}

		if (transformerPool != null) {
			try {
				/*
				 * determine source for XSLT transformation from
				 * 1) value attribute
				 * 2) requestedSessionKey
				 * 3) pattern
				 * 4) input message
				 *
				 * N.B. this order differs from untransformed parameters
				 */
				Source source;
				if (getValue() != null) {
					source = XmlUtils.stringToSourceForSingleUse(getValue(), namespaceAware);
				} else if (StringUtils.isNotEmpty(requestedSessionKey)) {
					Object sourceObject = session.get(requestedSessionKey);
					if (getType() == ParameterType.LIST && sourceObject instanceof List) {
						// larva can produce the sourceObject as list
						// noinspection unchecked
						List<String> items = (List<String>) sourceObject;
						XmlBuilder itemsXml = new XmlBuilder("items");
						for (String item : items) {
							XmlBuilder itemXml = new XmlBuilder("item");
							itemXml.setValue(item);
							itemsXml.addSubElement(itemXml);
						}
						source = XmlUtils.stringToSourceForSingleUse(itemsXml.asXmlString(), namespaceAware);
					} else if (getType() == ParameterType.MAP && sourceObject instanceof Map) {
						// larva can produce the sourceObject as map
						@SuppressWarnings("unchecked")
						Map<String, ? extends Serializable> items = (Map<String, ? extends Serializable>) sourceObject;
						source = buildMessageFromMap(items).asSource();
					} else {
						Message sourceMsg = Message.asMessage(sourceObject);
						sourceMsg = messageOrContextKeyValue(sourceMsg);
						if (!sourceMsg.isEmpty()) {
							log.debug("Parameter [{}] using sessionvariable [{}] as source for transformation", this::getName, () -> requestedSessionKey);
							source = sourceMsg.asSource();
						} else {
							log.debug("Parameter [{}] sessionvariable [{}] empty, no transformation will be performed", this::getName, () -> requestedSessionKey);
							source = null;
						}
					}
				} else if (StringUtils.isNotEmpty(getPattern())) {
					String sourceString = formatPattern(alreadyResolvedParameters, session);
					if (StringUtils.isNotEmpty(sourceString)) {
						log.debug("Parameter [{}] using pattern [{}] as source for transformation", this::getName, this::getPattern);
						source = XmlUtils.stringToSourceForSingleUse(sourceString, namespaceAware);
					} else {
						log.debug("Parameter [{}] pattern [{}] empty, no transformation will be performed", this::getName, this::getPattern);
						source = null;
					}
				} else if (message != null) {
						source = messageOrContextKeyValue(message).asSource();
				} else {
					source = null;
				}
				if (source != null) {
					if (isRemoveNamespaces()) {
						// TODO: There should be a more efficient way to do this
						String rnResult = XmlUtils.removeNamespaces(XmlUtils.source2String(source));
						source = XmlUtils.stringToSource(rnResult);
					}
					ParameterValueList pvl = paramList.getValues(message, session, namespaceAware);
					switch (getType()) {
						case NODE:
							return transformToDocument(source, pvl).getFirstChild();
						case DOMDOC:
							return transformToDocument(source, pvl);
						default:
							String transformResult = transformerPool.transformToString(source, pvl.getValueMap());
							if (StringUtils.isNotEmpty(transformResult)) {
								MimeType mimeType = (xpathResultType == OutputType.XML) ? MediaType.APPLICATION_XML : MediaType.TEXT_PLAIN;
								result = new Message(transformResult, new MessageContext().withMimeType(mimeType));
							}
					}
				}
			} catch (Exception e) {
				throw new ParameterException(this, "Parameter ["+getName()+"] exception on transformation to get parametervalue", e);
			}
		} else if (jsonPath != null) {
			/*
			 * determine source for JPath evaluation same as for XSLT / XPath, from
			 * 1) value attribute
			 * 2) requestedSessionKey
			 * 3) pattern
			 * 4) input message
			 *
			 * N.B. this order differs from untransformed parameters
			 */
			Object input;
			if (getValue() != null) {
				input = getValue();
			} else if (StringUtils.isNotEmpty(requestedSessionKey)) {
				input = getParameterValueFromSessionKey(session, requestedSessionKey);
			} else if (StringUtils.isNotEmpty(getPattern())) {
				input = formatPattern(alreadyResolvedParameters, session);
			} else if (message != null) {
				input = getParameterValueFromInputMessage(message);
			} else {
				input = null;
			}
			if (input != null && !(input instanceof Message m && m.isEmpty())) {
				try {
					result = JsonUtil.evaluateJsonPath(jsonPath, input);
				} catch (JsonPathNotFoundException e) {
					log.debug("Parameter [{}] jsonpath exception, cannot find path in input [{}]:", jsonPathExpression, input, e);
				} catch (JsonException e) {
					throw new ParameterException(this, e);
				}
			}
		} else {
			/*
			 * No XSLT transformation or JPath evaluation, determine primary result from
			 * 1) requestedSessionKey
			 * 2) pattern
			 * 3) value attribute
			 * 4) input message
			 *
			 * N.B. this order differs from transformed parameters.
			 */
			if (StringUtils.isNotEmpty(requestedSessionKey)) {
				result = getParameterValueFromSessionKey(session, requestedSessionKey);
			} else if (StringUtils.isNotEmpty(getPattern())) {
				result = formatPattern(alreadyResolvedParameters, session);
			} else if (getValue()!=null) {
				result = getValue();
			} else if (message != null) {
				result = getParameterValueFromInputMessage(message);
			} else {
				return null;
			}
		}

		if (result instanceof Message msg && msg.isNull()) {
			result = null; // Cannot remove this, ParameterValues may return null, and should fallback to `other` defaults.
		}

		if (result != null && !"".equals(result)) {
			// If result is not empty log it
			final Object finalResult = result;
			log.debug("Parameter [{}] resolved to [{}]", this::getName, ()-> isHidden() ? hide(finalResult.toString()) : finalResult);
		} else {
			// If result is empty then return specified default value
			Object valueByDefault=null;
			Iterator<DefaultValueMethods> it = getDefaultValueMethodsList().iterator();
			while (valueByDefault == null && it.hasNext()) {
				DefaultValueMethods method = it.next();
				switch(method) {
					case DEFAULTVALUE:
						valueByDefault = getDefaultValue();
						break;
					case SESSIONKEY:
						valueByDefault = session.get(requestedSessionKey);
						break;
					case PATTERN:
						valueByDefault = formatPattern(alreadyResolvedParameters, session);
						break;
					case VALUE:
						valueByDefault = getValue();
						break;
					case INPUT:
						try {
							valueByDefault=message.asString();
						} catch (IOException e) {
							throw new ParameterException(this, e);
						}
						break;
					default:
						throw new IllegalArgumentException("Unknown defaultValues method ["+method+"]");
				}
			}
			if (valueByDefault != null) {
				result = valueByDefault;
				final Object finalResult = result;
				log.debug("Parameter [{}] resolved to default value [{}]", this::getName, ()-> isHidden() ? hide(finalResult.toString()) : finalResult);
			}
		}

		if (getMaxLength() >= 0) {
			result = applyMaxLength(result);
		}

		if(result != null && getType().requiresTypeConversion) {
			try {
				Message message1 = Message.asMessage(result);
				return getValueAsType(message1, namespaceAware);
			} catch (IllegalArgumentException e) {
				return result; // oh no, we cannot convert to message! Return raw value.
			} catch (IOException e) {
				throw new ParameterException(this, "Could not convert parameter ["+getName()+"] to type ["+getType()+"]", e);
			}
		}

		return result;
	}

	private Message messageOrContextKeyValue(Message sourceMsg) throws ParameterException {
		String contextKey1 = getContextKey();
		if (StringUtils.isEmpty(contextKey1)) {
			return sourceMsg;
		}
		if (CONTEXT_KEY_WILDCARD.equals(contextKey1)) {
			return buildMessageFromMap(sourceMsg.getContext().getAll());
		}
		Serializable value = sourceMsg.getContext().get(contextKey1);
		if (value instanceof Map) {
			//noinspection unchecked
			return buildMessageFromMap((Map<String, Serializable>)value);
		}
		return Message.asMessage(value);
	}

	private Message buildMessageFromMap(Map<String, ? extends Serializable> items) throws ParameterException {
		try {
			MessageBuilder messageBuilder = new MessageBuilder();
			if ((getType() == ParameterType.JSON && transformerPool == null) || jsonPath != null) {
				buildJsonMessage(messageBuilder, items);
			} else {
				buildXmlMessage(messageBuilder, items);
			}
			return messageBuilder.build();
		} catch (IOException e) {
			throw new ParameterException(this, e);
		}
	}

	private void buildJsonMessage(MessageBuilder messageBuilder, Map<String, ? extends Serializable> items) throws ParameterException {
		try (JsonDocumentBuilder jsonBuilder = new JsonDocumentBuilder(messageBuilder.asJsonWriter());
			 ObjectBuilder jsonRoot = jsonBuilder.asObjectBuilder();
			 ObjectBuilder jsonItems = jsonRoot.addObjectField("items")
		) {
			for (Map.Entry<String, ? extends Serializable> item : items.entrySet()) {
				Serializable itemValue = item.getValue();
				if (itemValue instanceof Number number) {
					jsonItems.add(item.getKey(), number);
				} else if (itemValue instanceof String string) {
					jsonItems.add(item.getKey(), string);
				} else if (itemValue instanceof Boolean bool) {
					jsonItems.add(item.getKey(), bool);
				} else if (itemValue instanceof Message message) {
					jsonItems.add(item.getKey(), message.asString());
				} else if (itemValue != null) {
					jsonItems.add(item.getKey(), itemValue.toString());
				} else {
					jsonItems.addField(item.getKey()).close();
				}
			}
		} catch (SAXException | IOException e) {
			throw new ParameterException(this, e);
		}
	}

	private void buildXmlMessage(MessageBuilder messageBuilder, Map<String, ? extends Serializable> items) throws ParameterException {
		try (XmlDocumentBuilder xmlBuilder = new XmlDocumentBuilder("items", messageBuilder.asXmlWriter(), true);
			 ArrayBuilder xmlItems = xmlBuilder.asArrayBuilder("item")
		) {
			for (Map.Entry<String, ? extends Serializable> item : items.entrySet()) {
				INodeBuilder itemNode = xmlItems.addElement();
				try (ObjectBuilder itemElement = itemNode.startObject()) {
					itemElement.addAttribute("name", item.getKey());
					Serializable itemValue = item.getValue();
					if (itemValue instanceof Message message) {
						itemNode.setValue(message.asString());
					} else if (itemValue != null) {
						itemNode.setValue(itemValue.toString());
					} else {
						itemNode.setValue((String)null);
					}
				}
			}
		} catch (SAXException | IOException e) {
			throw new ParameterException(this, e);
		}
	}

	private Object getParameterValueFromInputMessage(Message message) throws ParameterException {
		return messageOrContextKeyValue(message);
	}

	@Nullable
	private Object getParameterValueFromSessionKey(PipeLineSession session, String requestedSessionKey) throws ParameterException {
		Object input = session.get(requestedSessionKey);
		if (input instanceof Message message1) {
			input = messageOrContextKeyValue(message1);
		} else if (input instanceof Map) {
			//noinspection unchecked
			input = buildMessageFromMap((Map<String, Serializable>)input);
		}
		if (log.isDebugEnabled() && (input == null ||
				((input instanceof String string) && string.isEmpty()) ||
				((input instanceof Message message1) && message1.isEmpty()))) {
			log.debug("Parameter [{}] session variable [{}] is empty", this::getName, () -> requestedSessionKey);
		}
		return input;
	}

	private Object applyMaxLength(final Object request) {
		if (request instanceof Message msg && msg.isRequestOfType(String.class)) { // Used by getMinLength and getMaxLength
			try {
				return applyMaxLength(msg.asString()); // WARNING this removes the MessageContext
			} catch (IOException e) {
				// Already checked for String, so this should never happen
			}
		}

		if (request instanceof String str) {
			return applyMaxLength(str);
		}

		// All other types
		return request;
	}

	private String applyMaxLength(String stringResult) {
		if (getMaxLength() >= 0 && stringResult.length() > getMaxLength()) { // Still trims length regardless of type
			log.debug("Trimming parameter [{}] because length [{}] exceeds maxLength [{}]", this::getName, stringResult::length, this::getMaxLength);
			return stringResult.substring(0, getMaxLength());
		}

		return stringResult;
	}

	/** Converts raw data to configured parameter type */
	protected abstract T getValueAsType(@NonNull Message request, boolean namespaceAware) throws ParameterException, IOException;

	private @Nullable String formatPattern(@Nullable ParameterValueList alreadyResolvedParameters, PipeLineSession session) throws ParameterException {
		if (pattern == null) {
			return null;
		}

		int findNextFrom = 0;
		int startNdx;
		int endNdx;

		// replace the named parameter with numbered parameters
		StringBuilder formatPattern = new StringBuilder();
		List<Object> params = new ArrayList<>();
		while (findNextFrom < pattern.length()) {
			// get name of parameter in pattern to be substituted
			startNdx = pattern.indexOf("{", findNextFrom);
			if (startNdx == -1) {
				// Append remainder of pattern to the output
				formatPattern.append(pattern, findNextFrom, pattern.length());
				break;
			} else {
				// Append skipped parts of pattern to the output
				formatPattern.append(pattern, findNextFrom, startNdx);
			}
			endNdx = pattern.indexOf("}", startNdx);
			if (endNdx == -1) {
				throw new ParameterException(this, new ParseException("Bracket is not closed", startNdx));
			}
			findNextFrom = endNdx + 1;
			ParameterPatternSubstitution substitutionPattern = ParameterPatternSubstitution.of(pattern.substring(startNdx + 1, endNdx));

			// get value
			Object substitutionValue = getValueForFormatting(alreadyResolvedParameters, session, substitutionPattern);
			if (substitutionValue instanceof Message substitutionMessage) {
				try {
					params.add(substitutionMessage.asString());
				} catch (IOException e) {
					throw new ParameterException(this, "Cannot convert substitution pattern ["+ substitutionPattern +"] from message to string", e);
				}
			} else {
				params.add(substitutionValue);
			}
			formatPattern.append('{').append(params.size()-1).append(getMessageFormat(substitutionPattern)).append('}');
		}
		try {
			return MessageFormat.format(formatPattern.toString(), params.toArray());
		} catch (Exception e) {
			throw new ParameterException(this, "Cannot format ["+ formatPattern +"] with arguments [" + paramsToString(params) + "]", e);
		}
	}

	private static String paramsToString(List<Object> params) {
		return params
				.stream()
				.map(o -> o == null ? "<null>" : o.getClass().getSimpleName() + ":" + o)
				.collect(Collectors.joining());
	}

	private Object preParseDateType(String rawValue, String formatType, String formatString) throws ParameterException {

		if (!(this instanceof DateParameter) && StringUtils.isEmpty(formatString)) {
			return rawValue;
		}

		String dfString;
		if (StringUtils.isNotEmpty(formatString)) {
			dfString = formatString;
		} else if ("time".equalsIgnoreCase(formatType) || (StringUtils.isEmpty(formatType) && ParameterType.TIME == type)) {
			dfString = "HH:mm:ss";
		} else if ("date".equalsIgnoreCase(formatType) || (StringUtils.isEmpty(formatType) && ParameterType.DATE == type)) {
			dfString = "yyyy-MM-dd";
		} else {
			dfString = DateFormatUtils.FORMAT_DATETIME_GENERIC;
		}
		DateFormat df = new SimpleDateFormat(dfString);
		try {
			return df.parse(rawValue);
		} catch (ParseException e) {
			throw new ParameterException(this, "Cannot parse [" + rawValue + "] as date", e);
		}
	}

	protected String getMessageFormat(ParameterPatternSubstitution substitution) {
		if ("millis".equalsIgnoreCase(substitution.formatType) || type == ParameterType.UNIX) {
			return ",number,#";
		}
		if (type == ParameterType.TIME && StringUtils.isEmpty(substitution.formatType)) {
			return ",time,HH:mm:ss";
		}
		if (type == ParameterType.DATE && StringUtils.isEmpty(substitution.formatType)) {
			return ",date,yyyy-MM-dd";
		}
		if (StringUtils.isEmpty(substitution.formatType)) {
			if (substitution.name.equalsIgnoreCase("now")) {
				return ",date," + DateFormatUtils.FORMAT_DATETIME_GENERIC;
			}
			return "";
		}
		if (StringUtils.isEmpty(substitution.formatString)) {
			return "," + substitution.formatType;
		}
		return "," + substitution.formatType + "," + substitution.formatString;
	}

	private @NonNull Object getValueForFormatting(@Nullable ParameterValueList alreadyResolvedParameters, PipeLineSession session, ParameterPatternSubstitution substitutionPattern) throws ParameterException {

		if (alreadyResolvedParameters != null) {
			ParameterValue paramValue = alreadyResolvedParameters.get(substitutionPattern.name);
			if (paramValue != null && paramValue.getValue() != null) {
				return paramValue.getValue();
			}
		}

		if (session.containsKey(substitutionPattern.name)) {
			Object substitutionValue = getSubstitutionValueFromSession(session, substitutionPattern);
			if (substitutionValue != null) {
				return substitutionValue;
			}
		}

		String nameLc = substitutionPattern.name.toLowerCase();
		Object substitutionValue = switch (nameLc) {
			case "now":
				if ("millis".equalsIgnoreCase(substitutionPattern.formatType) || ParameterType.UNIX == type) {
					yield TimeProvider.nowAsMillis();
				} else {
					yield TimeProvider.nowAsDate();
				}
			case "uid":
				yield UUIDUtil.createSimpleUUID();
			case "uuid":
				yield UUIDUtil.createRandomUUID();
			case "hostname":
				yield Misc.getHostname();
			case "principal":
				Principal principal;
				try {
					principal = session.getSecurityHandler().getPrincipal();
				} catch (NotImplementedException e) {
					yield null;
				}
				if (principal == null) {
					yield null;
				}
				yield principal.getName();
			case "fixeddate":
				if (!ConfigurationUtils.isConfigurationStubbed(configurationClassLoader)) {
					throw new ParameterException(this, "Parameter pattern [" + substitutionPattern.name + "] only allowed in stub mode");
				}

				// Parameter can be provided as a Date or a String. If using session.getString on a Date parameter, it will be formatted incorrectly
				Object fixedDateTime = session.get(PutSystemDateInSession.FIXEDDATE_STUB4TESTTOOL_KEY);

				if (fixedDateTime != null) {
					if (fixedDateTime instanceof Date date) {
						yield date;
					} else if (fixedDateTime instanceof String string) {
						yield preParseDateType(string, substitutionPattern.formatType, substitutionPattern.formatString);
					} else {
						yield null;
					}
				} else {
					// Get the default value
					yield preParseDateType(PutSystemDateInSession.FIXEDDATETIME, substitutionPattern.formatType, DateFormatUtils.FORMAT_DATETIME_GENERIC);
				}
			case "fixeduid":
				if (!ConfigurationUtils.isConfigurationStubbed(configurationClassLoader)) {
					throw new ParameterException(this, "Parameter pattern [" + substitutionPattern.name + "] only allowed in stub mode");
				}
				yield FIXEDUID;
			case "fixedhostname":
				if (!ConfigurationUtils.isConfigurationStubbed(configurationClassLoader)) {
					throw new ParameterException(this, "Parameter pattern [" + substitutionPattern.name + "] only allowed in stub mode");
				}
				yield FIXEDHOSTNAME;
			case "username":
				yield cf != null ? cf.getUsername() : "";
			case "password":
				yield cf != null ? cf.getPassword() : "";
			default:
				yield null;
		};
		if (substitutionValue != null) {
			return substitutionValue;
		}
		if (isIgnoreUnresolvablePatternElements()) {
			return "";
		} else {
			throw new ParameterException(this, "Parameter or session variable with name [" + substitutionPattern.name + "] in pattern [" + getPattern() + "] cannot be resolved");
		}
	}

	private @Nullable Object getSubstitutionValueFromSession(PipeLineSession session, ParameterPatternSubstitution substitutionPattern) throws ParameterException {
		Object substitutionValue = session.get(substitutionPattern.name);
		return switch (substitutionValue) {
			case null -> null;
			case Date substitutionValueDate -> getSubstitutionValueForDate(substitutionValueDate, substitutionPattern);
			case String stringValue -> preParseDateType(stringValue, substitutionPattern.formatType, substitutionPattern.formatString);
			default -> {
				String substitutionString = session.getString(substitutionPattern.name);
				if (substitutionString == null) {
					// The session had a non-null value for this key but could only get a NULL String from it? Throw exception.
					throw new ParameterException(this, "Cannot get substitution value as String from session key: " + substitutionPattern.name);
				}
				yield substitutionString;
			}
		};
	}

	/**
	 * @return the date when the format type is set, so the formatter knows how to format the Date object or return the date formatted
	 * as a String with the default format.
	 */
	private Object getSubstitutionValueForDate(Date date, ParameterPatternSubstitution substitutionPattern) {
		return (substitutionPattern.formatType != null || this instanceof DateParameter) ? date : formatDateToString(date, substitutionPattern.formatString);
	}

	/**
	 * @return the given date formatted by the given patternFormatString or the DateFormatUtils.FORMAT_DATETIME_GENERIC pattern if empty
	 */
	private String formatDateToString(Date date, String patternFormatString) {
		DateFormat df = new SimpleDateFormat(StringUtils.isNotEmpty(patternFormatString) ? patternFormatString : DateFormatUtils.FORMAT_DATETIME_GENERIC);
		return df.format(date);
	}

	@Override
	public String toString() {
		String expression = jsonPathExpression != null ? jsonPathExpression : xpathExpression;
		String expressionType = jsonPathExpression != null ? "jpathExpression" : "xpathExpression";
		String sessionKeyExpression = sessionKeyJPath != null ? sessionKeyJPath : sessionKeyXPath;
		String sessionKeyExpressionType = sessionKeyJPath != null ? "sessionKeyJPath" : "sessionKeyXPath";

		return "Parameter name=[" + name + "] defaultValue=[" + defaultValue + "] sessionKey=[" + sessionKey + "] "+ sessionKeyExpressionType+" =[" + sessionKeyExpression + "] "+expressionType+"=[" + expression + "] type=[" + type + "] value=[" + value + "]";
	}

	@Nullable
	private TransformerPool getTransformerPool() {
		return transformerPool;
	}

	/** Name of the parameter */
	@Override
	public void setName(String parameterName) {
		name = parameterName;
	}
	@Override
	public String getName() {
		return name;
	}

	protected void setType(ParameterType type) {
		this.type = type;
	}

	/** The value of the parameter, or the base for transformation using xpathExpression, jpathExpression or stylesheet, or formatting. */
	@Override
	public void setValue(@Nullable String value) {
		this.value = value;
	}

	/**
	 * Key of a PipelineSession-variable. <br/>If specified, the value of the PipelineSession variable is used as input for
	 * the xpathExpression, jpathExpression or stylesheet, instead of the current input message. <br/>If no xpathExpression, jpathExpression or stylesheet are
	 * specified, the value itself is returned. <br/>If the value '*' is specified, all existing sessionkeys are added as
	 * parameter of which the name starts with the name of this parameter. <br/>If also the name of the parameter has the
	 * value '*' then all existing sessionkeys are added as parameter (except tsReceived)
	 */
	@Override
	public void setSessionKey(@Nullable String string) {
		sessionKey = string;
	}

	/**
	 * Key of a {@link org.frankframework.stream.MessageContext} variable to use, instead of the Parameter value found from the input message or sessionKey. Use a {@literal *}
	 * to get an XML or JSON document containing all values from the {@link org.frankframework.stream.MessageContext}.
	 * This assumes that the input of this parameter is a {@link Message}, in which the contextKey will be looked up.
	 * <p>
	 * For instance: {@code <Param name="context.value" sessionKey="originalMessage" contextKey="Header.content-type" />} - this will look up the value of the
	 * context variable "Header.content-type" from the message found in the session variable "originalMessage".
	 */
	public void setContextKey(@Nullable String string) {
		contextKey = string;
	}

	/** Instead of a fixed <code>sessionKey</code> it's also possible to use a XPath expression applied to the input message to extract the name of the session-variable. */
	public void setSessionKeyXPath(@Nullable String string) {
		sessionKeyXPath = string;
	}

	/** Instead of a fixed <code>sessionKey</code> it's also possible to use a JPath expression applied to the input message to extract the name of the session-variable. */
	public void setSessionKeyJPath(@Nullable String string) {
		sessionKeyJPath = string;
	}

	/** URL to a stylesheet that wil be applied to the contents of the message or the value of the session-variable. */
	public void setStyleSheetName(@Nullable String stylesheetName){
		this.styleSheetName=stylesheetName;
	}

	/** the XPath expression to extract the parameter value from the (xml formatted) input or session-variable. */
	public void setXpathExpression(@Nullable String xpathExpression) {
		this.xpathExpression = xpathExpression;
	}

	/**
	 * The JPath expression to extract the parameter value from the input or session-variable.
	 * The input should be JSON or XML formatted, if it is XML formatter a simple XML-to-JSON conversion is done.
	 * When {@code jsonPathExpression} is set, then the value of the parameter will be derived using the same order
	 * of precedence as with {@code xpathExpression}.
	 */
	public void setJsonPathExpression(@Nullable String jsonPathExpression) {
		this.jsonPathExpression = jsonPathExpression;
	}

	/**
	 * If set to <code>2</code> or <code>3</code> a Saxon (net.sf.saxon) xslt processor 2.0 or 3.0 respectively will be used, otherwise xslt processor 1.0 (org.apache.xalan). <code>0</code> will auto-detect
	 * @ff.default 0
	 */
	public void setXsltVersion(int xsltVersion) {
		this.xsltVersion=xsltVersion;
	}

	/**
	 * Namespace definitions for xpathExpression. Must be in the form of a comma or space separated list of
	 * <code>prefix=namespaceuri</code> definitions. One entry can be without a prefix, that will define the default namespace.
	 */
	public void setNamespaceDefs(@Nullable String namespaceDefs) {
		this.namespaceDefs = namespaceDefs;
	}

	/**
	 * When set <code>true</code> namespaces (and prefixes) in the input message are removed before the stylesheet/xpathExpression is executed
	 * @ff.default <code>false</code>
	 */
	public void setRemoveNamespaces(boolean b) {
		removeNamespaces = b;
	}

	/** If the result of sessionKey, xpathExpression and/or stylesheet returns null or an empty string, this value is returned */
	public void setDefaultValue(@Nullable String string) {
		defaultValue = string;
	}

	/**
	 * Comma separated list of methods (<code>defaultValue</code>, <code>sessionKey</code>, <code>pattern</code>, <code>value</code> or <code>input</code>) to use as default value. Used in the order they appear until a non-null value is found.
	 * @ff.default <code>defaultValue</code>
	 */
	public void setDefaultValueMethods(@Nullable String string) {
		defaultValueMethods = string;
	}

	/**
	 * Value of parameter is determined using substitution and formatting, following MessageFormat syntax with named parameters. The expression can contain references
	 * to <code>session-variables</code> or other <code>parameters</code> using the {name-of-parameter} and is formatted using java.text.MessageFormat.
	 * <br/><b>NB: When referencing other <code>parameters</code> these MUST be defined before the parameter using pattern substitution.</b>
	 * <br/>
	 * <br/>
	 * If for instance <code>fname</code> is a parameter or session-variable that resolves to Eric, then the pattern
	 * 'Hi {fname}, how do you do?' resolves to 'Hi Eric, do you do?'.<br/>
	 * The following predefined reference can be used in the expression too:<ul>
	 * <li>{now}: the current system time</li>
	 * <li>{uid}: an unique identifier, based on the IP address and java.rmi.server.UID</li>
	 * <li>{uuid}: an unique identifier, based on the IP address and java.util.UUID</li>
	 * <li>{hostname}: the name of the machine the application runs on</li>
	 * <li>{username}: username from the credentials found using authAlias, or the username attribute</li>
	 * <li>{password}: password from the credentials found using authAlias, or the password attribute</li>
	 * <li>{principal}: Name of the current principal, similar to the {@link org.frankframework.pipes.GetPrincipalPipe}.</li>
	 * <li>{fixeddate}: fake date, for testing only</li>
	 * <li>{fixeduid}: fake uid, for testing only</li>
	 * <li>{fixedhostname}: fake hostname, for testing only</li>
	 * </ul>
	 * A guid can be generated using {hostname}_{uid}, see also
	 * <a href="http://java.sun.com/j2se/1.4.2/docs/api/java/rmi/server/uid.html">http://java.sun.com/j2se/1.4.2/docs/api/java/rmi/server/uid.html</a> for more information about (g)uid's or
	 * <a href="http://docs.oracle.com/javase/1.5.0/docs/api/java/util/uuid.html">http://docs.oracle.com/javase/1.5.0/docs/api/java/util/uuid.html</a> for more information about uuid's.
	 * <br/>
	 * When combining a date or time <code>pattern</code> like {now} or {fixeddate} with a DATE, TIME, DATETIME or TIMESTAMP <code>type</code>, the effective value of the attribute
	 * <code>formatString</code> must match the effective value of the formatString in the <code>pattern</code>.
	 */
	@Override
	public void setPattern(@Nullable String string) {
		pattern = string;
	}

	/** Alias used to obtain username and password, used when a <code>pattern</code> containing {username} or {password} is specified */
	public void setAuthAlias(@Nullable String string) {
		authAlias = string;
	}

	/** Default username that is used when a <code>pattern</code> containing {username} is specified */
	public void setUsername(@Nullable String string) {
		username = string;
	}

	/** Default password that is used when a <code>pattern</code> containing {password} is specified */
	public void setPassword(@Nullable String string) {
		password = string;
	}

	/** If set <code>true</code> pattern elements that cannot be resolved to a parameter or sessionKey are silently resolved to an empty string */
	public void setIgnoreUnresolvablePatternElements(boolean b) {
		ignoreUnresolvablePatternElements = b;
	}

	/**
	 * If set (>=0) and the length of the value of the parameter exceeds this maximum length, the length is trimmed to this maximum length.
	 * This only works for character (input) data.
	 * @ff.default -1
	 */
	public void setMaxLength(int i) {
		maxLength = i;
	}

	/**
	 * If set to <code>true</code>, the value of the parameter will not be shown in the log (replaced by asterisks)
	 * @ff.default <code>false</code>
	 */
	public void setHidden(boolean b) {
		hidden = b;
	}

	/**
	 * Set the mode of the parameter, which determines if the parameter is an INPUT, OUTPUT, or INOUT.
	 * This parameter only has effect for {@link StoredProcedureQuerySender}.
	 * An OUTPUT parameter does not need to have a value specified, but does need to have the type specified.
	 * Parameter values will not be updated, but output values will be put into the result of the
	 * {@link StoredProcedureQuerySender}.
	 * <b/>
	 * If not specified, the default is INPUT.
	 *
	 * @param mode INPUT, OUTPUT or INOUT.
	 */
	public void setMode(ParameterMode mode) {
		this.mode = mode;
	}

	protected record ParameterPatternSubstitution(String name, String formatType, String formatString) {

		static ParameterPatternSubstitution of(String substitutionValue) {
			String[] patternElements = substitutionValue.split(",");
			String formatName = patternElements[0].trim();
			String formatType = patternElements.length > 1 ? patternElements[1].trim() : null;
			String formatString = patternElements.length > 2 ? patternElements[2].trim() : null;

			return new ParameterPatternSubstitution(formatName, formatType, formatString);
		}
	}

	protected void setXpathResult(OutputType outputType) {
		this.xpathResultType = outputType;
	}
}
