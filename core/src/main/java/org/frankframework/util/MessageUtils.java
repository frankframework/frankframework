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
package org.frankframework.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;

import javax.xml.transform.TransformerException;

import jakarta.json.Json;
import jakarta.json.stream.JsonParser;
import jakarta.json.stream.JsonParsingException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.xml.soap.AttachmentPart;
import jakarta.xml.soap.MimeHeader;
import jakarta.xml.soap.SOAPException;

import org.apache.commons.io.FilenameUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.Header;
import org.apache.http.HttpEntity;
import org.apache.http.HttpHeaders;
import org.apache.http.HttpResponse;
import org.apache.logging.log4j.Logger;
import org.apache.tika.Tika;
import org.apache.tika.io.TikaInputStream;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.util.DigestUtils;
import org.springframework.util.MimeType;
import org.xml.sax.SAXException;

import com.ibm.icu.text.CharsetDetector;
import com.ibm.icu.text.CharsetMatch;

import org.frankframework.configuration.ConfigurationException;
import org.frankframework.receivers.MessageWrapper;
import org.frankframework.stream.Message;
import org.frankframework.stream.MessageBuilder;
import org.frankframework.stream.MessageContext;

public class MessageUtils {

	private static final Logger LOG = LogUtil.getLogger(MessageUtils.class);
	public static final Tika TIKA = new Tika();

	public static final int CHARSET_CONFIDENCE_LEVEL = AppConstants.getInstance().getInt("charset.confidenceLevel", 65);
	public static final String JSON_TEMPLATE_VALUE_QUOTED = "{\"%s\": \"%s\"}";
	public static final String JSON_TEMPLATE_VALUE_UNQUOTED = "{\"%s\": %s}";
	public static final String DEFAULT_MESSAGE_ID_PREFIX = "FFMSG";
	public static final String FALLBACK_MESSAGE_ID_PREFIX = "fallback-message-id";

	private MessageUtils() {
		throw new IllegalStateException("Don't construct utility class");
	}

	/**
	 * Fully read {@link InputStream} and create a message from it, so that the InputStream can be closed
	 * without losing the message contents.
	 */
	public static @NonNull Message fromInputStream(@Nullable InputStream inputStream, @NonNull MessageContext context, long expectedSize) throws IOException {
		if (inputStream == null) {
			return Message.nullMessage(context);
		}
		MessageBuilder messageBuilder = new MessageBuilder(expectedSize);
		try (inputStream; OutputStream outputStream = messageBuilder.asOutputStream()) {
			StreamUtil.copyStream(inputStream, outputStream, StreamUtil.BUFFER_SIZE);
		}
		return messageBuilder.build(context);
	}

	/**
	 * Fully read {@link InputStream} and create a message from it, so that the InputStream can be closed
	 * without losing the message contents.
	 */
	public static @NonNull Message fromInputStream(@Nullable InputStream inputStream) throws IOException {
		return fromInputStream(inputStream, new MessageContext(), Message.MESSAGE_MAX_IN_MEMORY);
	}

	/**
	 * Fully read {@link Reader} and create a Message from it, so that the Reader can be closed
	 * without losing the message contents.
	 */
	public static @NonNull Message fromReader(@Nullable Reader reader) throws IOException {
		if (reader == null) {
			return Message.nullMessage();
		}
		MessageBuilder messageBuilder = new MessageBuilder();
		try (reader; Writer writer = messageBuilder.asWriter()) {
			reader.transferTo(writer);
		}
		return messageBuilder.build();
	}

	/**
	 * Fetch metadata from the {@link HttpServletRequest} such as Content-Length, Content-Type (mimetype + charset)
	 */
	public static @NonNull MessageContext getContext(@NonNull HttpServletRequest request) {
		MessageContext result = new MessageContext();
		result.withCharset(request.getCharacterEncoding());
		int contentLength = request.getContentLength();
		result.withSize(contentLength);
		String contentType = request.getContentType();
		if(StringUtils.isNotEmpty(contentType)) {
			result.withMimeType(request.getContentType());
		}

		Enumeration<String> names = request.getHeaderNames();
		while(names.hasMoreElements()) {
			String name = names.nextElement();
			// https://datatracker.ietf.org/doc/html/rfc7230
			// Each header field consists of a case-insensitive field name followed by a colon (":"),
			// optional leading whitespace, the field value, and optional trailing whitespace.
			result.put(MessageContext.HEADER_PREFIX + name, request.getHeader(name).trim());
		}

		return result;
	}

	public static @NonNull MessageContext getContext(@NonNull Iterator<MimeHeader> mimeHeaders) {
		MessageContext result = new MessageContext();
		while (mimeHeaders.hasNext()) {
			MimeHeader header = mimeHeaders.next();
			String name = header.getName();
			if(HttpHeaders.CONTENT_TYPE.equalsIgnoreCase(name)) {
				result.withMimeType(header.getValue());
			} else {
				result.put(MessageContext.HEADER_PREFIX + name, header.getValue());
			}
		}
		return result;
	}

	public static @NonNull MessageContext getContext(@NonNull HttpResponse httpResponse) {
		MessageContext result = new MessageContext();
		HttpEntity entity = httpResponse.getEntity();
		if (entity != null) {
			result.withSize(entity.getContentLength());
			Header contentType = entity.getContentType();
			if (contentType != null) {
				result.withMimeType(contentType.getValue());
			}
		} else {
			Header contentTypeHeader = httpResponse.getFirstHeader(HttpHeaders.CONTENT_TYPE);
			if (contentTypeHeader != null) {
				result.withMimeType(contentTypeHeader.getValue());
			}
		}

		if (httpResponse.getAllHeaders() != null) {
			for(Header header: httpResponse.getAllHeaders()) {
				String name = header.getName();
				result.put(MessageContext.HEADER_PREFIX + name, header.getValue());
			}
		}

		return result;
	}

	/**
	 * If content is present (POST/PUT) one of the following headers must be set:<br/>
	 * Content-Length / Transfer-Encoding <br/>
	 * If neither header is present, or the size is <code>0</code> a <code>nullMessage</code> will be returned.
	 * @see <a href="https://www.rfc-editor.org/rfc/rfc7230#section-3.3">rfc7230</a>
	 */
	public static @NonNull Message parseContentAsMessage(@NonNull HttpServletRequest request) throws IOException {
		if (request.getContentLength() > 0 || request.getHeader("transfer-encoding") != null) {
			return fromInputStream(request.getInputStream(), getContext(request), request.getContentLength());
		} else {
			// We want the context because of the request headers
			return Message.nullMessage(getContext(request));
		}
	}

	public static @NonNull Message parse(@NonNull AttachmentPart soapAttachment) throws SOAPException {
		return new Message(soapAttachment.getRawContentBytes(), getContext(soapAttachment.getAllMimeHeaders()));
	}

	public static @Nullable Charset computeDecodingCharset(InputStream inputStream) throws IOException {
		return computeDecodingCharset(inputStream, CHARSET_CONFIDENCE_LEVEL);
	}

	private static @Nullable Charset computeDecodingCharset(InputStream inputStream, int confidence) throws IOException {
		CharsetDetector detector = new CharsetDetector();
		detector.setText(inputStream);
		CharsetMatch match = detector.detect();
		String charset = match.getName();

		if(match.getConfidence() > 90) {
			LOG.debug("Detected charset {} with confidence level [{}/{}]", charset, match.getConfidence(), confidence);
			return Charset.forName(charset);
		}

		// Guesstimate, encoding is not UTF-8 but either CP1252/Latin1/ISO-8859-1.
		if(charset.startsWith("windows-125")) {
			charset = "windows-1252"; // 1250/1/3 have a combined adoption rate of 1.6% assume 1252 instead!
		}
		if(match.getConfidence() >= confidence) {
			LOG.debug("Detected potential match [{}] with confidence level [{}/{}]", charset, match.getConfidence(), confidence);
			return Charset.forName(charset);
		}

		LOG.info("unable to detect charset, closest match [{}] did not meet confidence level [{}/{}]", charset, match.getConfidence(), confidence);
		return null; // Return NULL so calling method can fall back to the default charset.
	}

	/**
	 * Reads the first 10k bytes of (binary) messages to determine the charset when not present in the {@link MessageContext}.
	 * @throws IOException when it cannot read the first 10k bytes.
	 */
	public static @Nullable Charset computeDecodingCharset(@NonNull Message message) throws IOException {
		return computeDecodingCharset(message, CHARSET_CONFIDENCE_LEVEL);
	}

	/**
	 * Reads the first 10k bytes of (binary) messages to determine the charset when not present in the {@link MessageContext}.
	 * @param confidence percentage required to successfully determine the charset.
	 * @throws IOException when it cannot read the first 10k bytes.
	 */
	public static @Nullable Charset computeDecodingCharset(@NonNull Message message, int confidence) throws IOException {
		if (Message.isEmpty(message)) {
			return null;
		}
		if (StringUtils.isNotEmpty(message.getCharset()) && !StreamUtil.AUTO_DETECT_CHARSET.equalsIgnoreCase(message.getCharset())) {
			return Charset.forName(message.getCharset());
		}
		Charset charset = computeDecodingCharset(message.asInputStream(), confidence);
		if (charset == null) {
			LOG.debug("Unable to determine charset for message [{}]", message);
		} else {
			LOG.debug("update charset to message [{}] to [{}]", message, charset);
		}
		return updateMessageCharset(message, charset);
	}

	// Update the MessageContext charset field, it may not remain StreamUtil.AUTO_DETECT_CHARSET
	private static @Nullable Charset updateMessageCharset(@NonNull Message message, @Nullable Charset charset) {
		MessageContext context = message.getContext();
		context.withCharset(charset);
		return charset;
	}

	/**
	 * Returns the {@link MimeType} if present in the {@link MessageContext}.
	 */
	public static @Nullable MimeType getMimeType(Message message) {
		if (Message.isEmpty(message) || message.getContext().isEmpty()) {
			return null;
		}

		MimeType mimeType = message.getContext().get(MessageContext.METADATA_MIMETYPE);
		if (mimeType == null) {
			LOG.trace("no mimetype found in MessageContext");
			return null;
		}

		if (message.getCharset() != null && !"json".equals(mimeType.getSubtype()) && !StreamUtil.AUTO_DETECT_CHARSET.equalsIgnoreCase(message.getCharset())) { // And is character data?
			LOG.trace("found mimetype [{}] in MessageContext with charset [{}]", ()->mimeType, message::getCharset);
			return new MimeType(mimeType, Charset.forName(message.getCharset()));
		}

		LOG.trace("found mimetype [{}] in MessageContext without charset", mimeType);
		return mimeType;
	}

	public static boolean isMimeType(@NonNull Message message, @Nullable MimeType compareTo) {
		MessageContext context = message.getContext();
		MimeType mimeType = context.get(MessageContext.METADATA_MIMETYPE);
		return mimeType != null && mimeType.includes(compareTo);
	}

	/**
	 * Computes the {@link MimeType} when not available.
	 * <p>
	 * NOTE: This is a resource intensive operation, the first 64k is being read and stored in memory.
	 */
	@Nullable
	public static MimeType computeMimeType(@Nullable Message message) {
		return computeMimeType(message, null);
	}

	/**
	 * Computes the {@link MimeType} when not already available, attempts to resolve the Charset when of type TEXT.
	 * <p>
	 *    When there is no filename for the Message and Apache TIKA deduces mime type {@literal text/plain}, a heuristic is
	 *    applied. If the message starts with {@literal '<'} the mime type {@literal application/xml} is returned.
	 *    If the message starts with {@literal '['} or '&#123;' the mime type {@literal application/json} is returned.
	 *    Otherwise, it will be {@literal text/plain} as Apache TIKA returned.
	 * </p>
	 * @ff.note This might be a resource intensive operation, the first kilobytes of the message are potentially being read and stored in memory.
	 */
	@Nullable
	public static MimeType computeMimeType(@Nullable Message message, @Nullable String filename) {
		if (Message.isEmpty(message)) {
			return null;
		}

		MessageContext context = message.getContext();
		MimeType contextMimeType = getMimeType(message);
		if (contextMimeType != null) {
			LOG.debug("returning predetermined mimetype [{}]", contextMimeType);
			return contextMimeType;
		}

		String name = context.get(MessageContext.METADATA_NAME);
		if (StringUtils.isNotEmpty(filename)) {
			LOG.trace("using filename from MessageContext [{}]", name);
			name = filename;
		}

		try (TikaInputStream inputStream = TikaInputStream.get(message.asInputStream())) {
			String mediaType = TIKA.detect(inputStream, name);
			MimeType mimeType = MimeType.valueOf(mediaType);
			if (MediaType.TEXT_PLAIN.equalsTypeAndSubtype(mimeType) && StringUtils.isBlank(FilenameUtils.getExtension(name))) {
				// TIKA detects XML or JSON as text/plain when there is no filename, so manually do a check for JSON.
				// See also: https://stackoverflow.com/questions/48618629/apache-tika-detect-json-pdf-specific-mime-type#48619266
				mimeType = guessMimeType(message);
			}
			context.withMimeType(mimeType);
			if ("text".equals(mimeType.getType()) || (message.getCharset() != null && !"json".equals(mimeType.getSubtype()))) { // is of type 'text' or message has charset, but is not JSON
				// JSON should never have a charset in the mimetype
				Charset charset = computeDecodingCharset(message);
				if (charset != null) {
					LOG.debug("found mimetype [{}] with charset [{}]", mimeType, charset);
					return new MimeType(mimeType, charset);
				}
			}

			LOG.debug("found mimetype [{}]", mimeType);
			return mimeType;
		} catch (Exception t) {
			LOG.warn("error parsing message to determine mimetype", t);
			return null;
		}
	}

	/**
	 * Make an educated guess at a message's mimetype if Apache TIKA cannot determine it. This
	 * is an internal method of {@link #computeMimeType(Message)}, called with assumption that
	 * TIKA computed {@literal text/plain} and the message has been preserved.
	 * @param message Message for which to make educated guess of the mimetype.
	 * @return {@literal application/json} if the message started with '&#123' or {@literal '['},
	 * {@literal application/xml} if the message started with {@literal '<'}, otherwise {@literal text/plain}.
	 *
	 */
	private static @NonNull MimeType guessMimeType(@NonNull Message message) {
		// TIKA detects JSON as text/plain when there is no filename, so manually do a check for JSON.
		// See also: https://stackoverflow.com/questions/48618629/apache-tika-detect-json-pdf-specific-mime-type#48619266
		char firstChar;
		try (Reader in = message.asReader()) {
			do {
				int n = in.read();
				if (n == -1) {
					return MediaType.TEXT_PLAIN;
				}
				firstChar = (char)n;
			} while (Character.isWhitespace(firstChar));
		} catch (IOException e) {
			return MediaType.TEXT_PLAIN;
		}
		if ('<' == firstChar) {
			return MediaType.APPLICATION_XML;
		}
		if ('{' != firstChar && '[' != firstChar) {
			return MediaType.TEXT_PLAIN;
		}
		try (InputStream inputStream = message.asInputStream(); JsonParser parser = Json.createParser(inputStream)) {
			int i = 0;
			while (parser.hasNext() && i < 20) { // Don't validate whole file, max 20 parser-events, should be enough and improves performance.
				parser.next(); // Throw away the parse results as we only want to validate
				++i;
			}
			// If we can reach this we are JSON
			return MediaType.APPLICATION_JSON;
		} catch (JsonParsingException | IOException e) {
			// Ignore these exceptions, they indicate the message is not valid JSON
			LOG.trace("JSON Parsing exception", e);
			return MediaType.TEXT_PLAIN;
		}
	}

	/**
	 * Resource intensive operation, preserves the message and calculates an MD5 hash over the entire message.
	 */
	@SuppressWarnings("java:S4790") // MD5 usage is allowed for checksums
	@Nullable
	public static String generateMD5Hash(@NonNull Message message) {
		try (InputStream inputStream = message.asInputStream()) {
			return DigestUtils.md5DigestAsHex(inputStream);
		} catch (IllegalStateException | IOException e) {
			LOG.warn("unable to read Message or write the MD5 hash", e);
			return null;
		}
	}

	/**
	 * Resource intensive operation, preserves the message and calculates an CRC32 checksum over the entire message.
	 */
	@Nullable
	public static Long generateCRC32(@NonNull Message message) {
		try {
			CRC32 checksum = new CRC32();
			try (InputStream inputStream = new CheckedInputStream(message.asInputStream(), checksum)) {
				long size = IOUtils.consume(inputStream);
				message.getContext().withSize(size);
			}
			return checksum.getValue();
		} catch (IOException e) {
			LOG.warn("unable to read Message", e);
			return null;
		}
	}

	/**
	 * Resource intensive operation, calculates the binary size of a Message.
	 */
	public static long computeSize(@NonNull Message message) {
		try {
			long size = message.size();
			if (size > Message.MESSAGE_SIZE_UNKNOWN) {
				return size;
			}

			try (InputStream inputStream = message.asInputStream()) {
				long computedSize = IOUtils.consume(inputStream);
				message.getContext().withSize(computedSize);
				return computedSize;
			}
		} catch (IOException e) {
			LOG.warn("unable to read Message", e);
			return Message.MESSAGE_SIZE_UNKNOWN;
		}
	}

	/**
	 * Convert an object to a string.
	 */
	@Deprecated
	public static @Nullable String asString(@Nullable Object object) throws IOException {
		return switch (object) {
			case null -> null;
			case String string -> string;
			case Enum<?> enumObj -> enumObj.name();
			case Message message -> message.asString();
			case MessageWrapper<?> wrapper -> wrapper.getMessage().asString();
			default -> Message.asMessage(object).asString();
		};
	}

	/**
	 * Convert input value to a message in JSON format and mimetype. If the input value is already JSON, then it
	 * is returned as-is. If the value is in XML format, it will be converted to JSON using {@link UtilityTransformerPools#getXml2JsonTransformerPool()}.
	 * Otherwise the string-value of the input-value will be wrapped as JSON as {@code {"value": value}}.
	 */
	public static @NonNull Message convertToJsonMessage(@Nullable Object value) throws IOException, XmlException {
		return convertToJsonMessage(value, "value");
	}

	/**
	 * Convert input value to a message in JSON format and mimetype. If the input value is already JSON, then it
	 * is returned as-is. If the value is in XML format, it will be converted to JSON using {@link UtilityTransformerPools#getXml2JsonTransformerPool()}.
	 * Otherwise the string-value of the input-value will be wrapped as JSON as {@code {"valueName": value}}, using parameter {@code valueName} as
	 * name of the object.
	 */
	public static @NonNull Message convertToJsonMessage(@Nullable Object value, @NonNull String valueName) throws IOException, XmlException {
		Message message = Message.asMessage(value);
		MimeType mimeType = MessageUtils.computeMimeType(message);
		if (MediaType.APPLICATION_JSON.isCompatibleWith(mimeType)) {
			return message;
		}

		if (MediaType.APPLICATION_XML.isCompatibleWith(mimeType)) {
			try {
				TransformerPool tpXml2Json = UtilityTransformerPools.getXml2JsonTransformerPool();
				Map<String, Object> parameterValues = Collections.singletonMap("includeRootElement", true);
				return tpXml2Json.transform(message, parameterValues);
			} catch (ConfigurationException | TransformerException | SAXException e) {
				throw new XmlException("Cannot convert message from XML to JSON", e);
			}
		}
		String valueAsString = message.asString();
		String jsonTemplate = isBooleanOrNumber(value, valueAsString) ? JSON_TEMPLATE_VALUE_UNQUOTED : JSON_TEMPLATE_VALUE_QUOTED;
		Message result = new Message(jsonTemplate.formatted(valueName, valueAsString));
		result.getContext().withMimeType(MediaType.APPLICATION_JSON);
		return result;
	}

	private static boolean isBooleanOrNumber(@Nullable Object originalValue, @Nullable String valueAsString) {
		if (originalValue instanceof Boolean || originalValue instanceof Number) {
			return true;
		}
		if (valueAsString == null) {
			return false;
		}
		String trimmedValue = valueAsString.trim();
		if ("true".equalsIgnoreCase(trimmedValue) || "false".equalsIgnoreCase(trimmedValue)) {
			return true;
		}
		try {
			new BigDecimal(trimmedValue);
			return true;
		} catch (NumberFormatException e) {
			return false;
		}
	}

	/**
	 * Generate a randomised message-id prefixed with {@value DEFAULT_MESSAGE_ID_PREFIX}
	 */
	public static @NonNull String generateDefaultMessageId() {
		return generatePrefixedMessageId(DEFAULT_MESSAGE_ID_PREFIX);
	}

	/**
	 * Generate a randomised message-id prefixed with {@value DEFAULT_MESSAGE_ID_PREFIX}, then your custom message-prefix. The total
	 * length of the message-id is capped at 100 characters.
	 * @param prefix Custom prefix which will follow the {@literal DEFAULT_MESSAGE_ID_PREFIX}
	 */
	public static @NonNull String generateMessageId(String prefix) {
		return generatePrefixedMessageId(DEFAULT_MESSAGE_ID_PREFIX + "-" + prefix);
	}

	/**
	 * Generate a randomised message-id prefixed with just your custom message-prefix (no default prefix). The total length of the message-id is capped at 100 characters.
	 * @param prefix Custom prefix to the message-id
	 */
	public static @NonNull String generatePrefixedMessageId(String prefix) {
		String uuid = UUIDUtil.createNumericUUID();
		return StringUtils.truncate(prefix, 99 - uuid.length()) + "-" + uuid;
	}

	/**
	 * Generate a message-id prefixed with {@value FALLBACK_MESSAGE_ID_PREFIX}
	 */
	public static @NonNull String generateFallbackMessageId() {
		return generatePrefixedMessageId(FALLBACK_MESSAGE_ID_PREFIX);
	}

	public static boolean isFallbackMessageId(@NonNull String messageId) {
		return messageId.startsWith(FALLBACK_MESSAGE_ID_PREFIX);
	}
}
