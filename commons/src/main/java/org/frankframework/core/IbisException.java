/*
   Copyright 2013 Nationale-Nederlanden, 2021-2026 WeAreFrank!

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
package org.frankframework.core;

import java.lang.reflect.Method;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;

import javax.xml.transform.SourceLocator;
import javax.xml.transform.TransformerException;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.reflect.MethodUtils;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.xml.sax.SAXParseException;

import org.frankframework.util.ClassUtils;
import org.frankframework.util.StringUtil;

/**
 * Base Exception with compact but informative getMessage().
 *
 * @author Gerrit van Brakel
 */
@NullMarked
public class IbisException extends Exception {
	private static final String[] CAUSE_METHOD_NAMES = {
			"getCause",
			"getNextException",
			"getTargetException",
			"getException",
			"getSourceException",
			"getRootCause",
			"getCausedByException",
			"getNested",
			"getLinkedException",
			"getNestedException",
			"getLinkedCause",
			"getThrowable",
	};

	// Traverses the stack, filters out certain classes and aggregates messages.
	@Nullable private final String expandedMessage;

	public IbisException(String message) {
		this(message, null);
	}

	public IbisException(Throwable cause) {
		super(cause);

		expandedMessage = expandMessage(super.getMessage(), this);
	}

	public IbisException(String message, @Nullable Throwable cause) {
		super(message, cause);

		expandedMessage = expandMessage(super.getMessage(), this);
	}

	@Nullable
	public static String getExceptionSpecificDetails(Throwable t) {
		final String className = t.getClass().getCanonicalName();
		return switch (className) {
			case "jakarta.mail.internet.AddressException" -> {
				jakarta.mail.internet.AddressException ae = (jakarta.mail.internet.AddressException) t;
				final String parsedString = ae.getRef();
				final String errorMessage = StringUtils.isNotEmpty(parsedString) ? "[" + parsedString + "]" : null;
				final int column = ae.getPos() + 1;
				yield column > 0 ? StringUtil.concatStrings(errorMessage, " ", "at column [" + column + "]") : errorMessage;
			}
			case "org.xml.sax.SAXParseException" -> getSAXLocatorInformation((SAXParseException) t);
			case "javax.xml.transform.TransformerException" -> getTransformerLocatorInformation((TransformerException) t);
			case "java.sql.SQLException" -> {
				SQLException sqlException = (SQLException) t;
				String result = null;
				int errorCode = sqlException.getErrorCode();
				if (errorCode != 0) {
					result = "errorCode [" + errorCode + "]";
				}
				String sqlState = sqlException.getSQLState();
				if (StringUtils.isNotEmpty(sqlState)) {
					result = StringUtil.concatStrings("SQLState [" + sqlState + "]", ", ", result);
				}
				yield result;
			}
			case "oracle.jdbc.xa.OracleXAException" -> {
				oracle.jdbc.xa.OracleXAException oracleXAException = (oracle.jdbc.xa.OracleXAException) t;
				int xaError = oracleXAException.getXAError();
				yield xaError == 0 ? null : "xaError [" + xaError + "] xaErrorMessage [" + oracle.jdbc.xa.OracleXAException.getXAErrorMessage(xaError) + "]";
			}
			case null, default -> null;
		};
	}

	@Nullable
	private static String getSAXLocatorInformation(SAXParseException spe) {
		return compileLocatorInformation(spe.getSystemId(), spe.getLineNumber(), spe.getColumnNumber());
	}

	@Nullable
	private static String getTransformerLocatorInformation(TransformerException te) {
		SourceLocator locator = te.getLocator();
		if (locator == null) {
			return null;
		}

		return compileLocatorInformation(locator.getSystemId(), locator.getLineNumber(), locator.getColumnNumber());
	}

	@Nullable
	private static String compileLocatorInformation(String systemId, int line, int column) {
		String locationInfo = null;
		if (StringUtils.isNotEmpty(systemId)) {
			locationInfo = "SystemId [" + systemId + "]";
		}
		if (line >= 0) {
			locationInfo = StringUtil.concatStrings(locationInfo, " ", "line [" + line + "]");
		}
		if (column >= 0) {
			locationInfo = StringUtil.concatStrings(locationInfo, " ", "column [" + column + "]");
		}
		return locationInfo;
	}

	protected String expandMessage(@Nullable String msg, Throwable e) {
		return expandMessage(msg, e, IbisException.class::isInstance);
	}

	public static String expandMessage(@Nullable String msg, Throwable e, Predicate<Throwable> filter) {
		String result = null;
		List<@Nullable String> msgChain = getMessages(e, msg);
		Throwable t = e;
		for (String message : msgChain) {
			String exceptionType = (t == null || filter.test(t)) ? "" : "(" + ClassUtils.classNameOf(t) + ")";
			message = StringUtil.concatStrings(exceptionType, " ", message);
			result = StringUtil.concatStrings(result, ": ", message);
			t = getCause(t);
		}
		if (result == null) {
			// do not replace the following with toString(), this causes an endless loop. GvB
			result = "no message in exception: " + e.getClass().getCanonicalName();
		}
		return result;
	}

	/**
	 * <p>Introspects the {@code Throwable} to obtain the cause.</p>
	 *
	 * <p>The method searches for methods with specific names that return a
	 * {@code Throwable} object. This will pick up most wrapping exceptions,
	 * including those from JDK 1.4.
	 *
	 * <p>The default list searched for are {@link #CAUSE_METHOD_NAMES}.
	 *
	 * <p>If none of the above is found, returns {@code null}.</p>
	 */
	@Nullable
	private static Throwable getCause(@Nullable Throwable t) {
		Throwable cause = getRootCause(t);
		if ((cause == null || cause.equals(t)) && t != null && t.getSuppressed().length > 0) {
			return t.getSuppressed()[0];
		}
		return cause;
	}

	@Nullable
	private static Throwable getRootCause(@Nullable Throwable throwable) {
		if (throwable == null) {
			return null;
		}

		final Throwable cause = throwable.getCause();
		if (cause != null) {
			return cause;
		}

		return Stream.of(CAUSE_METHOD_NAMES)
				.map(m -> getCauseUsingMethodName(throwable, m))
				.filter(Objects::nonNull)
				.findFirst()
				.orElse(null);
	}

	/**
	 * Gets a {@link Throwable} by method name, used to be part of Commons lang 3: ExceptionUtils.getCause
	 *
	 * @param throwable  The exception to examine.
	 * @param methodName  The name of the method to find and invoke.
	 * @return The wrapped exception, or {@code null} if not found.
	 */
	@Nullable
	private static Throwable getCauseUsingMethodName(final Throwable throwable, @Nullable final String methodName) {
		if (methodName != null) {
			final Method method = MethodUtils.getMethodObject(throwable.getClass(), methodName);
			if (method != null && Throwable.class.isAssignableFrom(method.getReturnType())) {
				try {
					return (Throwable) method.invoke(throwable);
				} catch (final ReflectiveOperationException ignored) {
					// exception ignored
				}
			}
		}
		return null;
	}

	@SuppressWarnings("java:S3776") // Suppress method complexity
	public static List<@Nullable String> getMessages(Throwable t, @Nullable String message) {
		Throwable cause = getCause(t);
		List<@Nullable String> result;
		if (cause != null && cause != t) {
			String causeMessage = cause.getMessage();
			String causeToString = cause.toString();

			if (cause instanceof IbisException) {
				// in case of an IbisException, the recursion already happened in cause.getMessage(), so do not call getMessages() here.
				result = new ArrayList<>();
				result.add(causeMessage);
			} else {
				result = getMessages(cause, causeMessage);
			}
			if (StringUtils.isNotEmpty(message) && (message.equals(causeMessage) || message.equals(causeToString))) {
				message = null;
			}
			if (StringUtils.isNotEmpty(message) && StringUtils.isNotEmpty(causeToString) && message.endsWith(causeToString)) {
				message = message.substring(0, message.length() - causeToString.length());
			}
			if (StringUtils.isNotEmpty(message) && StringUtils.isNotEmpty(causeMessage) && message.endsWith(causeMessage)) {
				message = message.substring(0, message.length() - causeMessage.length());
			}
		} else {
			result = new ArrayList<>();
		}
		if (StringUtils.isNotEmpty(message) && message.endsWith(": ")) {
			message = message.substring(0, message.length() - 2);
		}
		String specificDetails = getExceptionSpecificDetails(t);
		if (StringUtils.isNotEmpty(specificDetails)) {
			boolean tailContainsDetails = false;
			for (String part : result) {
				if (part != null && part.contains(specificDetails)) {
					tailContainsDetails = true;
					break;
				}
			}
			if (!tailContainsDetails) {
				message = StringUtil.concatStrings(specificDetails, ": ", message);
			}
		}
		result.addFirst(message);
		return result;
	}

	@Override
	public @Nullable String getMessage() {
		return expandedMessage;
	}
}
