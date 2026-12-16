package org.frankframework.senders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.frankframework.testutil.TestAssertions.assertEqualsIgnoreCRLF;
import static org.frankframework.testutil.mock.WaitUtils.waitForState;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import org.frankframework.core.Adapter;
import org.frankframework.core.PipeLine;
import org.frankframework.core.PipeLineSession;
import org.frankframework.core.SenderException;
import org.frankframework.core.SenderResult;
import org.frankframework.pipes.PutInSessionPipe;
import org.frankframework.stream.Message;
import org.frankframework.testutil.MessageTestUtils;
import org.frankframework.testutil.TestFileUtils;
import org.frankframework.util.RunState;
import org.frankframework.util.SpringUtils;

@Isolated
public class ParallelSendersTest extends SenderTestBase<ParallelSenders> {

	private static final String BASEPATH = "/Senders/ParallelSenders/";
	protected static final long DELAY_MILLIS = 500L;

	@AfterEach
	@Override
	public void tearDown() {
		closeConfiguration();
		super.tearDown();
	}

	@Override
	public ParallelSenders createSender() {
		return new ParallelSenders();
	}

	protected String getExpectedTestFile(String path) throws IOException {
		return TestFileUtils.getTestFile(BASEPATH+path);
	}

	protected static class TestSender extends DelaySender {
		public TestSender(String name) {
			setName(name);
			setDelayTime(DELAY_MILLIS);
		}
	}

	@Test
	public void test10SubSenders() throws Exception {
		long startTime = System.currentTimeMillis();
		for (int i = 0; i < 10; i++) {
			sender.addSender(new TestSender("Sender"+i));
		}

		sender.configure();
		sender.start();

		String expected = getExpectedTestFile("test10SubSenders.txt");
		assertNotNull(expected, "cannot find expected result file");

		Message message = new Message("<dummy/>");
		String result = sender.sendMessageOrThrow(message, session).asString();
		assertEqualsIgnoreCRLF(expected, result);

		long duration = System.currentTimeMillis() - startTime;
		long maxDuration = DELAY_MILLIS + 1000;
		assertTrue(duration < maxDuration, "Test took ["+duration+"]s, maxDuration ["+maxDuration+"]s");
	}

	@Test
	public void test10SubSendersNonRepeatableMessage() throws Exception {
		long startTime = System.currentTimeMillis();
		for (int i = 0; i < 10; i++) {
			sender.addSender(new TestSender("Sender"+i));
		}

		sender.configure();
		sender.start();

		String expected = getExpectedTestFile("test10SubSendersNonRepeatableMessage.txt");
		assertNotNull(expected, "cannot find expected result file");

		Message message = MessageTestUtils.getNonRepeatableMessage(MessageTestUtils.MessageType.CHARACTER_UTF8);
		String result = sender.sendMessageOrThrow(message, session).asString();
		assertEqualsIgnoreCRLF(expected, result);

		long duration = System.currentTimeMillis() - startTime;
		long maxDuration = DELAY_MILLIS + 1000;
		assertTrue(duration < maxDuration, "Test took ["+duration+"]s, maxDuration ["+maxDuration+"]s");
	}

	@Test
	@Tag("slow")
	public void test5wrappersWith10SubSenders() throws Exception {
		long startTime = System.currentTimeMillis();

		int amountOfDelaySendersInWrapper = 5;
		for (int i = 0; i < 10; i++) {
			SenderSeries wrapper = getConfiguration().createBean();
			wrapper.setName("Wrapper"+i);
			for (int j = 0; j < amountOfDelaySendersInWrapper; j++) {
				wrapper.addSender(new TestSender("Wrapper"+i+"-Sender"+j));
			}
			sender.addSender(wrapper);
		}

		sender.configure();
		sender.start();

		String expected = getExpectedTestFile("test5wrappersWith10SubSenders.txt");
		assertNotNull(expected, "cannot find expected result file");

		Message message = new Message("<dummy/>");
		String result = sender.sendMessageOrThrow(message, session).asString();
		assertEqualsIgnoreCRLF(expected, result);

		long duration = System.currentTimeMillis() - startTime;
		long maxDuration = (DELAY_MILLIS * amountOfDelaySendersInWrapper) + 1000;
		assertTrue(duration < maxDuration, "Test took ["+duration+"]s, maxDuration ["+maxDuration+"]s");
	}

	@Test
	public void testSingleExceptionHandling() throws Exception {
		sender.addSender(new ExceptionThrowingSender());
		sender.configure();
		sender.start();

		SenderResult result = sender.sendMessage(new Message("fakeInput"), session);

		assertFalse(result.isSuccess());
		assertThat(result.getResult().asString()).contains("<result senderClass=\"ExceptionThrowingSender\" type=\"SenderException\" success=\"false\">fakeException</result>");
	}

	@Test
	public void testExceptionHandling() throws Exception {
		sender.addSender(new EchoSender());
		sender.addSender(new ExceptionThrowingSender());
		sender.addSender(new EchoSender());

		sender.configure();
		sender.start();

		SenderResult result = sender.sendMessage(new Message("fakeInput"), session);

		assertFalse(result.isSuccess());
	}

	@Test
	public void testReturnedSessionKeys() throws Exception {
		// Arrange
		Adapter adapter1 = getConfiguration().createBean();
		PipeLine pipeLine1 = SpringUtils.createBean(adapter1);
		PutInSessionPipe pipe1 = SpringUtils.createBean(adapter1);
		pipe1.setName("Put Return value in Session");
		pipe1.setSessionKey("sessionKey1");
		pipe1.setValue("value1");
		pipeLine1.addPipe(pipe1);
		adapter1.setPipeLine(pipeLine1);
		adapter1.setName("Adapter1");
		adapter1.configure();
		adapter1.start();
		getConfiguration().addAdapter(adapter1);

		Adapter adapter2 = getConfiguration().createBean();
		PipeLine pipeLine2 = SpringUtils.createBean(adapter2);
		PutInSessionPipe pipe2 = SpringUtils.createBean(adapter2);
		pipe2.setName("Put Return value in Session");
		pipe2.setSessionKey("sessionKey2");
		pipe2.setValue("value2");
		pipeLine2.addPipe(pipe2);
		adapter2.setPipeLine(pipeLine2);
		adapter2.setName("Adapter2");
		adapter2.configure();
		adapter2.start();
		getConfiguration().addAdapter(adapter2);

		FrankSender sender1 = SpringUtils.createBean(adapter);
		sender1.setTarget("Adapter1");
		sender1.setReturnedSessionKeys("sessionKey1");

		FrankSender sender2 = SpringUtils.createBean(adapter);
		sender2.setTarget("Adapter2");
		sender2.setReturnedSessionKeys("sessionKey2");

		sender.addSender(sender1);
		sender.addSender(sender2);

		sender.configure();
		sender.start();

		waitForState(adapter1, RunState.STARTED);
		waitForState(adapter2, RunState.STARTED);

		// Act
		SenderResult result = sender.sendMessage(new Message("fakeInput"), session);

		// Assert
		assertThat(session)
				.containsKey("sessionKey1")
				.containsKey("sessionKey2");
		assertThat(session.getString("sessionKey1")).isEqualTo("value1");
		assertThat(session.getString("sessionKey2")).isEqualTo("value2");
		assertThat(result.isSuccess()).isTrue();
	}

	@Test
	public void testResultSenderResultWith3SendersAsync() throws Exception {
		// Arrange
		for (int i = 0; i < 10; i++) {
			sender.addSender(new SlowRenderer());
		}

		sender.configure();
		sender.start();

		Message inputMessage = MessageTestUtils.getNonRepeatableMessage(MessageTestUtils.MessageType.CHARACTER_UTF8);

		// Act
		String result = sender.sendMessageOrThrow(inputMessage, session).asString();

		// Assert
		session.close();

		String expected = getExpectedTestFile("testResultSenderResultWith3SendersAsync.txt");
		assertNotNull(expected, "cannot find expected result file");
		assertEquals(expected, result);
	}

	// Sender Class to find threading issues in parallel execution
	private static class SlowRenderer extends AbstractSenderWithParameters {
		@Override
		@SuppressWarnings("java:S2925")
		public @NonNull SenderResult sendMessage(@NonNull Message message, @NonNull PipeLineSession session) throws SenderException {
			int random = (int) (Math.random() * 20);
			try {
				Thread.sleep(random);
				return new SenderResult(message.asString());
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new SenderException(e);
			} catch (IOException e) {
				throw new SenderException(e);
			}
		}
	}

	private static class ExceptionThrowingSender extends AbstractSender {
		@Override
		public @NonNull SenderResult sendMessage(@NonNull Message message, @NonNull PipeLineSession session) throws SenderException {
			throw new SenderException("fakeException");
		}
	}
}
