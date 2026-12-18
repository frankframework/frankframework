package org.frankframework.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.sql.SQLException;
import java.util.stream.Stream;

import javax.xml.transform.SourceLocator;
import javax.xml.transform.TransformerException;

import jakarta.jms.JMSException;
import jakarta.mail.internet.AddressException;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.xml.sax.Locator;
import org.xml.sax.SAXParseException;

import lombok.AllArgsConstructor;
import lombok.Getter;
import oracle.jdbc.xa.OracleXAException;

public class IbisExceptionTest {

	@Test
	void twoNestedExceptionsWithDifferentMessages() {
		IbisExceptionSubClass exception = new IbisExceptionSubClass("Some text here", new NullPointerException("some other text here"));
		String result = exception.getMessage();

		assertEquals("prefixSome text here: (NullPointerException) some other text here", result);
	}

	@Test
	void twoNestedExceptionsWithTheSameMessage() {
		IbisExceptionSubClass exception = new IbisExceptionSubClass(new NullPointerException("Some other text here"));
		String result = exception.getMessage();

		assertEquals("prefix: (NullPointerException) Some other text here", result);
	}

	@Test
	void testRecursiveExceptionMessageSearch() {
		String msg1 = "Pipe [StubbedSender] msgId [Test Tool correlation id] exceptionOnResult [[error]]";
		IbisException exception1 = new IbisException(msg1);
		assertEquals(msg1, exception1.getMessage());

		String msg2 = "Pipe [StubbedSender] msgId [Test Tool correlation id] caught exception: " + exception1.getMessage();
		IbisException exception2 = new IbisException(msg2, exception1);
		assertEquals(msg2, exception2.getMessage());

		String msg3 = "IbisLocalSender [CallAdapter-sender] exception calling JavaListener [TestErrorAdapter_Stub]: " + exception2.getMessage();
		IbisException exception3 = new IbisException(msg3, exception2);
		assertEquals(msg3, exception3.getMessage());

		String msg4 = "Pipe [CallAdapter] msgId [Test Tool correlation id] caught exception: " + exception3.getMessage();
		IbisException exception4 = new IbisException(msg4, exception3);
		assertEquals(msg4, exception4.getMessage());

		String msg5 = "IbisLocalSender [CallAdapter-sender] exception calling JavaListener [NestedAdapter_04]: " + exception4.getMessage();
		IbisException exception5 = new IbisException(msg5, exception4);
		assertEquals(msg5, exception5.getMessage());
	}

	@Test
	void noMessageInException() {
		IbisException exception = new IbisException(new IbisException(""));
		String result = exception.getMessage();

		assertNotNull(result);
		assertTrue(result.contains("no message in exception: org.frankframework.core.IbisException"));
	}

	@Test
	void exceptionWithSpecificDetailsEmpty() {
		IbisException exception = new IbisException(new AddressException("some text"));
		String result = exception.getMessage();

		assertEquals("(AddressException) some text", result);
	}

	@Test
	void exceptionWithSpecificDetails() {
		IbisException exception = new IbisException(new AddressException("test", "ref", 14));
		String result = exception.getMessage();

		assertEquals("(AddressException) [ref] at column [15]: test", result);
	}

	private static Stream<Arguments> sqlExceptions() {
		return Stream.of(
				Arguments.of("text: (SQLException) sql reason: (SQLException) spice it up with a suppressed message", new SQLException("sql reason")),
				Arguments.of("text: (SQLException) sql reason: rootException", new SQLException("sql reason", new IbisException("rootException"))),
				Arguments.of("text: (SQLException) errorCode [1234]: sql reason: rootException", new SQLException("sql reason", null, 1234, new IbisException("rootException"))),
				Arguments.of("text: (SQLException) SQLState [xyz]: sql reason: rootException", new SQLException("sql reason", "xyz", new IbisException("rootException"))),
				Arguments.of("text: (SQLException) SQLState [xyz], errorCode [1234]: sql reason: rootException", new SQLException("sql reason", "xyz", 1234, new IbisException("rootException")))
		);
	}

	@ParameterizedTest
	@MethodSource("sqlExceptions")
	void sqlExceptions(String expectedMessage, SQLException cause) {
		SQLException nextException = new SQLException("spice it up with a suppressed message");
		cause.setNextException(nextException); // This should be picked up by the 'ExceptionUtils.getCause(t)'
		// Arrange
		IbisException exception = new IbisException("text", cause);

		// Act
		String result = exception.getMessage();

		// Assert
		assertEquals(expectedMessage, result);
	}

	private static Stream<Arguments> oracleXaExceptions() {
		return Stream.of(
				Arguments.of("text: (OracleXAException) XAErr (0): Internal XA Error ORA-1234 SQLErr (0)", new OracleXAException(1234, 0)),
				Arguments.of("text: (OracleXAException) xaError [5678] xaErrorMessage [Internal XA Error]: XAErr (5678): Internal XA Error ORA-1234 SQLErr (0)", new OracleXAException(1234, 5678)),
				Arguments.of("text: (OracleXAException) xaError [1234] xaErrorMessage [Internal XA Error]: XAErr (1234): Internal XA Error ORA-1234 SQLErr (0): (SQLException) SQLState [xyz], errorCode [1234]: sql reason: rootException", new OracleXAException(new SQLException("sql reason", "xyz", 1234, new IbisException("rootException")), 1234))
		);
	}

	@ParameterizedTest
	@MethodSource("oracleXaExceptions")
	void sqlExceptions(String expectedMessage, OracleXAException cause) {
		// Arrange
		IbisException exception = new IbisException("text", cause);

		// Act
		String result = exception.getMessage();

		// Assert
		assertEquals(expectedMessage, result);
	}

	@Test
	void sqlExceptionWithSpecificDetailsAsTheMessageOfInnerException() {
		IbisException exception = new IbisException("SQLState1 [state1]", new SQLException("reason", "state", new IbisException("SQLState2 [state2]")));
		String result = exception.getMessage();

		assertEquals("SQLState1 [state1]: (SQLException) SQLState [state]: reason: SQLState2 [state2]", result);
	}

	@Test
	void testRecursiveExceptionMessageSearchUseToString() {
		String rootMessage = "root msg";
		Exception rootException = new AddressException(rootMessage);
		String message2 = rootException.toString();
		Exception exception2 = new IbisException(message2, rootException);
		Exception exception3 = new IbisException("Message3: " + exception2.getMessage(), exception2);
		String result = exception3.getMessage();

		assertEquals("Message3: (AddressException) " + rootMessage, result);
	}

	@Test
	void testRecursiveExceptionMessageSearchUseToStringShort() {
		String rootMessage = "root msg";
		Exception rootException = new AddressException(rootMessage);
		String message2 = rootException.toString();
		Exception exception2 = new IbisException(message2, rootException);
		String result = exception2.getMessage();

		assertEquals("(AddressException) " + rootMessage, result);
	}

	@Test
	void testJmsException() {
		IOException root = new IOException("rootMsg");
		JMSException jmsException = new JMSException("reason", "errorCode");
		jmsException.setLinkedException(root); // This should be picked up by the 'ExceptionUtils.getCause(t)'
		Exception ibisException = new IbisException("wrapper", jmsException);

		String result = ibisException.getMessage();

		assertEquals("wrapper: (JMSException) reason: (IOException) rootMsg", result);
	}

	private static Stream<Arguments> differentLocators() {
		return Stream.of(
				Arguments.of("wrapper: (SAXParseException) reason", new TestLocator("abc", null, -1, -1)),
				Arguments.of("wrapper: (SAXParseException) SystemId [xyz]: reason", new TestLocator("abc", "xyz", -1, -1)),
				Arguments.of("wrapper: (SAXParseException) line [13] column [37]: reason", new TestLocator("abc", null, 13, 37)),
				Arguments.of("wrapper: (SAXParseException) SystemId [xyz] line [13] column [37]: reason", new TestLocator("abc", "xyz", 13, 37))
		);
	}

	@ParameterizedTest
	@MethodSource("differentLocators")
	void testSAXParseException(String expectedMessage, Locator locator) {
		// Arrange
		IOException root = new IOException("spice it up with a suppressed message");
		SAXParseException saxException = new SAXParseException("reason", locator);
		saxException.addSuppressed(root); // This should be picked up by the 'ExceptionUtils.getCause(t)'
		Exception ibisException = new IbisException("wrapper", saxException);

		// Act
		String result = ibisException.getMessage();

		// Assert
		assertEquals(expectedMessage + ": (IOException) spice it up with a suppressed message", result);
	}

	private static Stream<Arguments> differentSourceLocators() {
		return Stream.of(
				Arguments.of("wrapper: (TransformerException) reason", null),
				Arguments.of("wrapper: (TransformerException) reason", new TestLocator("abc", null, -1, -1)),
				Arguments.of("wrapper: (TransformerException) SystemId [xyz]: reason", new TestLocator("abc", "xyz", -1, -1)),
				Arguments.of("wrapper: (TransformerException) line [13] column [37]: reason", new TestLocator("abc", null, 13, 37)),
				Arguments.of("wrapper: (TransformerException) SystemId [xyz] line [13] column [37]: reason", new TestLocator("abc", "xyz", 13, 37))
		);
	}

	@ParameterizedTest
	@MethodSource("differentSourceLocators")
	void testTransformerException(String expectedMessage, SourceLocator locator) {
		// Arrange
		IOException root = new IOException("spice it up with a suppressed message");
		TransformerException saxException = new TransformerException("reason", locator);
		saxException.addSuppressed(root); // This should be picked up by the 'ExceptionUtils.getCause(t)'
		Exception ibisException = new IbisException("wrapper", saxException);

		// Act
		String result = ibisException.getMessage();

		// Assert
		assertEquals(expectedMessage + ": (IOException) spice it up with a suppressed message", result);
	}

	private static class IbisExceptionSubClass extends IbisException {
		private IbisExceptionSubClass(Throwable t) {
			this("", t);
		}

		private IbisExceptionSubClass(String errMsg, Throwable t) {
			super("prefix" + errMsg, t);
		}
	}

	@AllArgsConstructor
	private static class TestLocator implements Locator, SourceLocator {
		@Nullable @Getter String publicId;
		@Nullable @Getter String systemId;
		@Getter int lineNumber;
		@Getter int columnNumber;
	}
}
