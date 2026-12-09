package org.frankframework.ladybug;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.ConcurrentModificationException;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.wearefrank.ladybug.TestTool;

import org.frankframework.core.ISender;
import org.frankframework.stream.Message;
import org.frankframework.stream.MessageContext;

public class LadybugReportGeneratorTest {

	private static final String CID = "abc-123";

	/**
	 * When the message context cannot be read (e.g. it is modified concurrently by another thread),
	 * the checkpoint must still be created, with an empty message context, instead of failing the calling thread.
	 */
	@Test
	@SuppressWarnings("unchecked")
	void checkpointIsCreatedWhenMessageContextCannotBeExtracted() {
		LadybugReportGenerator generator = new LadybugReportGenerator();
		TestTool testtool = mock(TestTool.class);
		generator.setTestTool(testtool);

		ArgumentCaptor<Map<String, Object>> contextCapture = ArgumentCaptor.forClass(Map.class);
		when(testtool.startpoint(any(), any(), any(), any(), contextCapture.capture())).thenAnswer(a -> a.getArguments()[3]);

		MessageContext brokenContext = mock(MessageContext.class);
		when(brokenContext.entrySet()).thenThrow(new ConcurrentModificationException());
		Message message = spy(new Message("String data"));
		doReturn(brokenContext).when(message).getContext();

		Message result = assertDoesNotThrow(() -> generator.senderInput(mock(ISender.class), CID, message));

		assertSame(message, result);
		assertTrue(contextCapture.getValue().isEmpty(), "message context should be empty when it cannot be extracted");
	}

	@Test
	void getInputFromFixedValue() {
		LadybugReportGenerator generator = new LadybugReportGenerator();
		TestTool testtool = mock(TestTool.class);

		generator.setTestTool(testtool);

		ArgumentCaptor<String> cidcapture = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> nameCapture = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> valueCapture = ArgumentCaptor.forClass(String.class);

		when(testtool.inputpoint(cidcapture.capture(), any(), nameCapture.capture(), valueCapture.capture(), anyMap())).thenAnswer(a -> a.getArguments()[3]);

		String result = generator.getInputFromFixedValue(CID, "String data");

		assertEquals("String data", result);
		assertEquals(CID, cidcapture.getValue());
		assertEquals("getInputFromFixedValue", nameCapture.getValue());
		assertEquals("String data", valueCapture.getValue());
	}

	@Test
	void getInputFromSessionKey() throws IOException {
		LadybugReportGenerator generator = new LadybugReportGenerator();
		TestTool testtool = mock(TestTool.class);

		generator.setTestTool(testtool);


		ArgumentCaptor<String> cidcapture = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> nameCapture = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<Message> valueCapture = ArgumentCaptor.forClass(Message.class);

		when(testtool.inputpoint(cidcapture.capture(), any(), nameCapture.capture(), valueCapture.capture(), anyMap())).thenAnswer(a -> a.getArguments()[3]);

		Message result = generator.getInputFromSessionKey(CID, "key-name", new Message("String data"));

		assertEquals("String data", result.asString());
		assertEquals(CID, cidcapture.getValue());
		assertEquals("getInputFromSessionKey key-name", nameCapture.getValue());
		assertEquals(result, valueCapture.getValue());
	}

	@Test
	void getDefaultValue() {
		LadybugReportGenerator generator = new LadybugReportGenerator();
		TestTool testtool = mock(TestTool.class);

		generator.setTestTool(testtool);

		ArgumentCaptor<String> cidcapture = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> nameCapture = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> valueCapture = ArgumentCaptor.forClass(String.class);

		when(testtool.inputpoint(cidcapture.capture(), any(), nameCapture.capture(), valueCapture.capture(), anyMap())).thenAnswer(a -> a.getArguments()[3]);

		String result = generator.getDefaultValue(CID, "String data");

		assertEquals("String data", result);
		assertEquals(CID, cidcapture.getValue());
		assertEquals("getDefaultValue", nameCapture.getValue());
		assertEquals("String data", valueCapture.getValue());
	}
}
