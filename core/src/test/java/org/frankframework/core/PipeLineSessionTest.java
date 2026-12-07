package org.frankframework.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.apache.commons.io.input.ReaderInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.frankframework.stream.Message;
import org.frankframework.stream.SerializableFileReference;
import org.frankframework.testutil.MessageTestUtils;
import org.frankframework.testutil.MessageTestUtils.MessageType;
import org.frankframework.util.TimeProvider;
import org.frankframework.util.UUIDUtil;

/**
 * Lots of bugs tests, focus on getMessage(String)
 */
public class PipeLineSessionTest {

	private PipeLineSession session;

	@BeforeEach
	public void setUp() {
		session = new PipeLineSession();

		Map<String, Object> map = new HashMap<>();
		map.put("1", 1);
		map.put("2", true);
		map.put("3", "string");

		List<Object> list = new ArrayList<>(map.values());
		list.add("123");
		list.add("456");
		list.add("789");

		//noinspection OverwrittenKey
		session.put("key1", "test");
		//noinspection OverwrittenKey
		session.put("key1", "test1"); // Overwrite a key
		session.put("key2", new Message("test2"));
		session.put("key3", "test3".getBytes());
		session.put("key4", new ByteArrayInputStream("test4".getBytes()));
		session.put("key5", list);
		session.put("key6", list.toArray());
		session.put("key7", TimeProvider.nowAsDate());
		session.put("key8", 123);
		session.put("key8b", "456");
		session.put("key8c", new Message("456"));
		session.put("key8d", "456".getBytes());
		session.put("key9", true);
		session.put("key9b", "true");
		session.put("key9c", "false");
		session.put("key10", map);
		session.put("key11", 123L);
		session.put("key11b", "456");

		session.put("enum", PipeLine.ExitState.SUCCESS);
	}

	@Test
	public void testPutWithCloseable() {
		// Arrange
		InputStream closeable = new ReaderInputStream(new StringReader("xyz"));

		// Act
		session.put("x", closeable);

		// Assert
		assertTrue(session.getCloseables().contains(closeable));
	}

	@Test
	public void testPutAllWithCloseable() {
		// Arrange
		InputStream closeable = new ReaderInputStream(new StringReader("xyz"));
		Map<String, Object> values = new HashMap<>();
		values.put("v1", 1);
		values.put("v2", 2);
		values.put("x", closeable);

		// Act
		session.putAll(values);

		// Assert
		assertTrue(session.getCloseables().contains(closeable));
	}

	@Test
	public void testString() {
		assertEquals("test1", session.get("key1"));
		assertEquals("test1", session.get("key1", "default"));
		assertEquals("default", session.get("key1a", "default"));
	}

	@Test
	public void testTsSentTsReceived() {
		Instant tsReceived = Instant.ofEpochMilli(1634150000000L);
		Instant tsSent = Instant.ofEpochMilli(1634500000000L);

		// Should set the value as a String
		PipeLineSession.updateListenerParameters(session, null, null, tsReceived, tsSent);

		assertEquals(tsReceived, session.getTsReceived());
		assertEquals(tsSent, session.getTsSent());

		// Sets the raw value
		session.put(PipeLineSession.TS_RECEIVED_KEY, tsReceived);
		session.put(PipeLineSession.TS_SENT_KEY, tsSent);

		assertEquals(tsReceived, session.getTsReceived());
		assertEquals(tsSent, session.getTsSent());
	}

	@Test
	public void testGetMessage() throws Exception {
		Message message1 = session.getMessage("key1");
		Message message2 = session.getMessage("key2");
		Message message3 = session.getMessage("key3");
		Message message4 = session.getMessage("key4");
		Message message5 = session.getMessage("doesnt-exist");

		assertEquals("test1", message1.asString());
		assertEquals("test2", message2.asString());
		assertEquals("test3", message3.asString());
		assertEquals("test4", message4.asString());
		assertTrue(message5.isEmpty(), "If key does not exist, result message should be empty");
		assertFalse(((Message) session.get("key2")).isNull(), "SessionKey 'key2' stored in Message should not be closed after reading value");
	}

	@Test
	public void testGetString() {
		String message1 = session.getString("key1");
		String message2 = session.getString("key2");
		String message3 = session.getString("key3");
		String message4 = session.getString("key4");
		String message5 = session.getString("doesnt-exist");
		String enumValue = session.getString("enum");

		assertEquals("test1", message1);
		assertEquals("test2", message2);
		assertEquals("test3", message3);
		assertEquals("test4", message4);
		assertNull(message5, "If key does not exist, result string should be NULL");
		assertFalse(((Message) session.get("key2")).isNull(), "SessionKey 'key2' stored in Message should not be closed after reading value");

		assertEquals("SUCCESS", enumValue);
	}

	@Test
	public void testList() {
		assertEquals("[1, true, string, 123, 456, 789]", session.get("key5").toString());
	}

	@Test
	public void testArray() {
		assertInstanceOf(Object[].class, session.get("key6"));
		Object[] array = (Object[]) session.get("key6");
		assertEquals(6, array.length);
	}

	@Test
	public void testDate() {
    assertInstanceOf(Date.class, session.get("key7"));
	}

	@Test
	public void testInteger() {
		// Arrange
		session.put("key8e", "123");
		session.put("key8f", 123L);
		session.put("key8g", new Message("123"));

		// Act / Assert
		assertEquals(123, session.getInteger("key8"));
		assertEquals(123, session.getInteger("key8e"));
		assertEquals(123, session.getInteger("key8f"));
	}

	@Test
	public void testIntegerWithDefault() {
		assertEquals(123, session.get("key8"));
		assertEquals(123, session.get("key8", 0));
		assertEquals(0, session.get("key8a", 0));
		assertEquals(456, session.get("key8b", 0));
		assertEquals(456, session.get("key8c", 0));
		assertEquals(456, session.get("key8d", 0));

		assertFalse(((Message) session.get("key8c")).isNull(), "SessionKey 'key8c' stored in Message should not be closed after reading value");
	}

	@Test
	public void testBoolean() {
		// Arrange
		session.put("key9d", "true");
		session.put("key9e", "false");

		// Act / Assert
		assertTrue(session.getBoolean("key9"));
		assertTrue(session.getBoolean("key9d"));
		assertFalse(session.getBoolean("key9e"));
		assertNull(session.getBoolean("key-not-there"));
	}

	@Test
	public void testBooleanWithDefault() {
		assertTrue((Boolean) session.get("key9"));
		assertTrue(session.get("key9", false));
		assertFalse(session.get("key9a", false));
		assertTrue(session.get("key9b", false));
		assertFalse(session.get("key9c", true));
	}

	@Test
	public void testMap() {
    	assertInstanceOf(Map.class, session.get("key10"));
		@SuppressWarnings("unchecked")
		Map<String, Object> map = (Map<String, Object>) session.get("key10");
		assertEquals(3, map.size());
	}

	@Test
	public void testLongWithDefault() {
		assertEquals(123L, session.get("key11"));
		assertEquals(123L, session.get("key11", 0L));
		assertEquals(0L, session.get("key11a", 0L));
		assertEquals(456L, session.get("key11b", 0L));
	}

	@Test
	public void ladybugStubMessageIDTest() {
		String messageId = "I am a messageID!";

		session.put(PipeLineSession.MESSAGE_ID_KEY, messageId); // key inserted as String
		assertEquals(messageId, session.getMessageId());

		session.put(PipeLineSession.MESSAGE_ID_KEY, new Message(messageId)); // key inserted as Message
		assertEquals(messageId, session.getMessageId());
	}

	@Test
	public void ladybugStubCorrelationIDTest() {
		String correlationId = "I am something else";

		session.put(PipeLineSession.CORRELATION_ID_KEY, correlationId); // key inserted as String
		assertEquals(correlationId, session.getCorrelationId());

		session.put(PipeLineSession.CORRELATION_ID_KEY, new Message(correlationId)); // key inserted as Message
		assertEquals(correlationId, session.getCorrelationId());
	}

	@Test
	public void testMergeToParentSession() {
		// Arrange
		PipeLineSession from = new PipeLineSession();
		PipeLineSession to = new PipeLineSession();
		String keys = "a,b";
		from.put("a", 15);
		from.put("b", 16);

		// Act
		from.mergeToParentSession(keys, to);

		// Assert
		assertEquals(from,to);
	}

	@Test
	public void testMergeToParentContextMap() {
		// Arrange
		PipeLineSession from = new PipeLineSession();
		PipeLineSession to = new PipeLineSession();
		String keys = "a,b";
		from.put("a", 15);
		from.put("b", 16);

		Message message1 = new Message("17");
		from.put("c", message1);
		to.put("c", message1);

		// Act
		from.mergeToParentSession(keys, to);

		// Assert
		assertEquals(from,to);
	}

	@Test
	public void testMergeToParentContextMap2() throws Exception {
		// Arrange
		PipeLineSession parent = new PipeLineSession();
		Message originalA = new Message("0");
		parent.put("a", originalA);
		Message originalB = new Message("2");
		parent.put("b", originalB);

		// Act
		for(int i = 1; i <= 10; i++) {
			AutoCloseable closeable = mock(AutoCloseable.class);
			try (PipeLineSession sub = new PipeLineSession()) {
				sub.put(PipeLineSession.MESSAGE_ID_KEY, "my-mid");
				sub.put("a", Message.asMessage(parent.getMessage("a").asString()));
				Message bMessage = Message.asMessage(parent.getMessage("b").asString());
				sub.put("b", bMessage);
				sub.put(PipeLineSession.ORIGINAL_MESSAGE_KEY, bMessage);

				sub.scheduleCloseOnSessionExit(closeable);
				sub.scheduleCloseOnSessionExit(closeable); // Just for good measure, add it twice..
				sub.put("c", closeable); // Store under `c` which we merge later on

				for(int j = 1; j <= 10; j++) {

					Message streamMessage = spy(MessageTestUtils.getMessage(MessageType.BINARY));
					Message closeMe = spy(Message.asMessage(""+j));
					sub.put("d", closeMe);
					try (PipeLineSession child = new PipeLineSession(sub)) {
						assertEquals(j, sub.getInteger("d"));

						int valueA = child.getInteger("a") + 1;
						Message valueAsMessage = Message.asMessage(""+valueA);
						child.put("a", valueAsMessage); // Should be a string-value Message
						child.put("b", Message.asMessage(sub.getMessage("b").asString()));

						child.put("d", streamMessage);

						// Overwrite values
						child.put("c", i);
						child.put("d", j);
						child.put(PipeLineSession.MESSAGE_ID_KEY, UUIDUtil.createRandomUUID());
						child.put(PipeLineSession.ORIGINAL_MESSAGE_KEY, UUIDUtil.createRandomUUID());

						child.mergeToParentSession("a,b,,  c  ,;mid;originalMessage;d", sub);
					}

					assertEquals(1, sub.getCloseables().size()); // <<< Keeps growing without the change!
					assertEquals(j, sub.getInteger("d")); // Only 1 `d`, with the correct value.
				}

				assertEquals(10, sub.getInteger("a"));
				assertEquals(10, sub.getInteger("d"));
				assertEquals("my-mid", sub.get(PipeLineSession.MESSAGE_ID_KEY));
				assertEquals("2", sub.getString(PipeLineSession.ORIGINAL_MESSAGE_KEY));

				sub.mergeToParentSession("b,c", parent);
			}
			verify(closeable, times(1)).close();

			assertEquals(i, parent.get("c"));
		}


		// Assert
		assertEquals(0, parent.getCloseables().size());
		assertEquals(originalA, parent.get("a"));
		assertEquals("2", parent.getMessage("b").asString());
		assertEquals(10, parent.get("c"));
		assertNull(parent.get("d"));
	}

	@ParameterizedTest
	@CsvSource(value = {"*", ","})
	public void testMergeToParentSessionCopyAllKeys(String keysToCopy) throws Exception {
		// Arrange
		PipeLineSession from = new PipeLineSession();
		PipeLineSession to = new PipeLineSession();
		to.put(PipeLineSession.MESSAGE_ID_KEY, "my-parent-mid");
		to.put(PipeLineSession.ORIGINAL_MESSAGE_KEY, "my-original-message");
		Message message = new Message("a message");
		Message messageOfCloseable = Message.asMessage(SerializableFileReference.of("a message is closeable", StandardCharsets.UTF_8.name()));
		BufferedReader closeable1 = new BufferedReader(new StringReader("a closeable"));
		Message closeable2 = new Message(new StringReader("a message is closeable"));
		from.put("a", 15);
		from.put("b", 16);
		from.put("c", message);
		from.put("d", closeable1);
		from.put("__e", closeable2);
		from.put("f", messageOfCloseable);
		from.put(PipeLineSession.MESSAGE_ID_KEY, "my-child-mid");
		from.put(PipeLineSession.ORIGINAL_MESSAGE_KEY, "my-child-message");

		// Act
		from.mergeToParentSession(keysToCopy, to);

		from.close();

		// Assert

		assertEquals("my-parent-mid", to.get(PipeLineSession.MESSAGE_ID_KEY));
		assertEquals("my-original-message", to.get(PipeLineSession.ORIGINAL_MESSAGE_KEY));

		// Remove the above keys from both "to" and "from" and then check that they are otherwise equal
		from.remove(PipeLineSession.MESSAGE_ID_KEY);
		from.remove(PipeLineSession.ORIGINAL_MESSAGE_KEY);
		to.remove(PipeLineSession.MESSAGE_ID_KEY);
		to.remove(PipeLineSession.ORIGINAL_MESSAGE_KEY);

		assertEquals(from,to);

		assertFalse(to.getCloseables().contains(message));
		assertFalse(to.getCloseables().contains(messageOfCloseable));
		assertTrue(to.getCloseables().contains(closeable1));
		assertFalse(to.getCloseables().contains(closeable2));
		assertFalse(((Message) to.get("c")).isNull());
		assertEquals("a message", ((Message) to.get("c")).asString());
		assertEquals("a closeable", ((BufferedReader) to.get("d")).readLine());
	}

	@ParameterizedTest
	@CsvSource(value = {"*", ","})
	public void testMergeToParentSessionCopyAllKeysExceptMessageId(String keysToCopy) {
		// Arrange
		PipeLineSession from = new PipeLineSession();
		PipeLineSession to = new PipeLineSession();
		from.put("key-1", "value-1");
		from.put(PipeLineSession.MESSAGE_ID_KEY, "sub-adapter-mid");

		to.put(PipeLineSession.MESSAGE_ID_KEY, "parent-adapter-mid");

		// Act
		from.mergeToParentSession(keysToCopy, to);

		from.close();

		// Assert
		assertEquals("value-1", to.get("key-1"));
		assertEquals("parent-adapter-mid", to.get(PipeLineSession.MESSAGE_ID_KEY));
	}

	@Test
	public void testMergeToParentSessionLimitedKeys() throws Exception {
		// Arrange
		PipeLineSession from = new PipeLineSession();
		PipeLineSession to = new PipeLineSession();

		SerializableFileReference sfr1 =  SerializableFileReference.of("m1", StandardCharsets.UTF_8.name());
		SerializableFileReference sfr2 =  SerializableFileReference.of("m2", StandardCharsets.UTF_8.name());
		Message message1 = Message.asMessage(sfr1); // Message should contain a closeable not a string, in order to be eligible for closing
		Message message2 = Message.asMessage(sfr2);

		String keys = "a,c";
		from.put("a", 15);
		from.put("b", 16);
		from.put(PipeLineSession.EXIT_CODE_CONTEXT_KEY, "exitCode");
		from.put(PipeLineSession.EXIT_STATE_CONTEXT_KEY, "exitState");

		// Same key different objects; same object different keys.
		// Afterwards message1 should be closed and message2 should not be.
		from.put("d", message1);
		from.put("e", message2);
		to.put("d", message2);

		// Act
		from.mergeToParentSession(keys, to);

		from.close();

		// Assert
		assertEquals(5, to.size());
		assertTrue(to.containsKey("a"));
		assertTrue(to.containsKey("c"));
		assertTrue(to.containsKey(PipeLineSession.EXIT_CODE_CONTEXT_KEY));
		assertTrue(to.containsKey(PipeLineSession.EXIT_STATE_CONTEXT_KEY));
		assertEquals(15, to.get("a"));
		assertNull(to.get("c"));

		assertEquals("m2", message2.asString());
	}

	@Test
	public void testMergeToParentSessionEmptyKeys() {
		PipeLineSession from = new PipeLineSession();
		PipeLineSession to = new PipeLineSession();
		from.put("a", 15);
		from.put("b", 16);
		from.mergeToParentSession("", to);
		assertEquals(0,to.size());
	}

	@Test
	public void testNotCloseSystemCloseables() throws Exception {
		// Arrange
		AutoCloseable jmsSession = mock(AutoCloseable.class);
		session.put("__JmsSession", jmsSession);
		doAnswer(params -> fail("Should not close JMS Session")).when(jmsSession).close();

		AutoCloseable jdbcConnection = mock(AutoCloseable.class);
		session.put("CloseThis", jdbcConnection);

		// Act
		session.close();

		// Assert
		verify(jdbcConnection, times(1)).close();
	}

	@Test
	public void testPutAllCallsCustomPut() {
		// Arrange
		Map<String, Object> map = new HashMap<>();
		map.put("enum", TestEnumInSession.A);

		// Demonstrate that in original map, we put the enum-value
		assertEquals(TestEnumInSession.A, map.get("enum"));

		// Act
		session.putAll(map);

		// Assert
		// Demonstrate that using putAll we call put which will put the string-value in the session.
		assertEquals("A", session.get("enum"));
	}

	@Test
	public void testPutEnumInSessionNormalSessionKey() {
		// Act
		session.put("enum", TestEnumInSession.A);

		// Assert
		assertEquals("A", session.get("enum"));
		TestEnumInSession expectedNull = session.getAsType("enum"); // Need to assign to an Enum variable to get the right type
		assertThat(expectedNull).isNull();

		TestEnumInSession result = session.removeIfType("enum");
		assertNull(result);
		assertTrue(session.containsKey("enum"));
	}

	@Test
	public void testPutEnumInSessionSystemSessionKey() {
		// Arrange
		String key = PipeLineSession.SYSTEM_MANAGED_RESOURCE_PREFIX + "enum";

		// Act
		session.put(key, TestEnumInSession.B);

		assertEquals(TestEnumInSession.B, session.get(key));
		assertEquals(TestEnumInSession.B, session.getAsType(key));
		assertEquals(TestEnumInSession.B, session.removeIfType(key));
		assertFalse(session.containsKey(key));
	}

	@Test
	@SuppressWarnings("java:S5845") // Sonar: assert on dissimilar types
	public void testGetNestedMapKeys() {
		// Arrange
		Map<String, String> nestedMap = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		nestedMap.put("field1", "value1");
		nestedMap.put("field2", "value2");

		// Act
		session.put("nestedMap", nestedMap);

		// Act / Assert
		assertNotSame(nestedMap, session.get("nestedMap"));
		assertEquals(nestedMap, session.get("nestedMap")); // Not same, but still equals

		// Act
		session.put("nestedMap.field3", "value3");

		// Act / Assert
		assertNotEquals(nestedMap, session.get("nestedMap")); // Not equals b/c sub-map has been modified with extra entry "field3"
		assertEquals("value1", session.get("nestedMap.field1"));
		assertEquals("value2", session.get("nestedMap.field2"));
		assertEquals("value3", session.get("nestedMap.field3"));
		assertNull(session.get("nestedMap.field4"));

		Object nestedMapReturn = session.get("nestedMap");
		//noinspection unchecked
		Map<String, String> subMap = assertInstanceOf(Map.class, nestedMapReturn);
		assertThat(subMap)
				.containsEntry("field1", "value1")
				.containsEntry("field2", "value2")
				.containsEntry("field3", "value3")
		;
	}

	@Test
	public void testCaseInsensitiveKeyAccess() {
		assertEquals("test1", session.get("key1"));
		assertEquals("test1", session.get("Key1"));
		assertEquals("test1", session.get("KEY1"));
	}

	private enum TestEnumInSession { A, B }
}
