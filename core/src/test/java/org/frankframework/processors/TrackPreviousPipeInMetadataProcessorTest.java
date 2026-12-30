package org.frankframework.processors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import org.frankframework.pipes.EchoPipe;
import org.frankframework.stream.Message;
import org.frankframework.stream.MessageContext;

public class TrackPreviousPipeInMetadataProcessorTest extends PipeProcessorTestBase {
	private static final String INPUT_MESSAGE_TEXT = "input message";

	@Test
	void testPreviousPipeValue() throws Exception {
		EchoPipe pipe = createPipe(EchoPipe.class, "Echo pipe", "success");
		pipe.configure();
		pipe.start();

		Message input = new Message(INPUT_MESSAGE_TEXT);

		Message result = processPipeLine(input);

		assertTrue(result.getContext().containsKey(MessageContext.CONTEXT_PREVIOUS_PIPE));
		assertEquals("Echo pipe", result.getContext().get(MessageContext.CONTEXT_PREVIOUS_PIPE));
		assertEquals(INPUT_MESSAGE_TEXT, result.asString());
	}

	@Test
	void testPreviousPipeValueInCombinationWithPostProcessPipeResult() throws Exception {
		// Arrange
		EchoPipe pipe = createPipe(EchoPipe.class, "Echo pipe", "success");
		pipe.setRestoreMovedElements(true);
		pipe.configure();
		pipe.start();
		session.put("mineraalwater", "water");

		Message input = new Message("<xml>{sessionKey:mineraalwater}</xml>");

		// Act
		Message result = processPipeLine(input);

		// Assert
		assertEquals("<xml>water</xml>", result.asString());

		assertTrue(result.getContext().containsKey(MessageContext.CONTEXT_PREVIOUS_PIPE));
		assertEquals("Echo pipe", result.getContext().get(MessageContext.CONTEXT_PREVIOUS_PIPE));
	}
}
