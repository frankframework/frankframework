package org.frankframework.pipes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.util.stream.Stream;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import org.frankframework.core.PipeLineSession;
import org.frankframework.core.PipeRunResult;
import org.frankframework.stream.Message;

public class FixedForwardPipeTest extends PipeTestBase<FixedForwardPipe> {

	@Override
	public FixedForwardPipe createPipe() {
		return new FixedForwardPipe() {
			@Override
			public @Nullable PipeRunResult doPipe(@NonNull Message message, @NonNull PipeLineSession session) {
				return null;
			}
		};
	}

	@Test
	public void testPlain() throws Exception {
		configureAndStartPipe();
		assertFalse(pipe.skipPipe(null, session));
	}

	@Test
	public void testSkipOnEmptyInput() throws Exception {
		pipe.setSkipOnEmptyInput(true);
		configureAndStartPipe();
		assertTrue(pipe.skipPipe(null, session));
		assertTrue(pipe.skipPipe(new Message(""), session));
		assertTrue(pipe.skipPipe(new Message((String)null), session));
		assertFalse(pipe.skipPipe(new Message("a"), session));
	}

	public static Stream<Arguments> testSkipOnOnlyIfSessionKey() {
		return Stream.of(
				arguments(Message.nullMessage(), true),
				arguments(null, true),
				arguments("null", true),
				arguments("a", false)
		);
	}

	@ParameterizedTest
	@MethodSource
	public void testSkipOnOnlyIfSessionKey(Object sessionKeyValue, boolean expected) throws Exception {
		pipe.setOnlyIfSessionKey("onlyIfSessionKey");
		configureAndStartPipe();
		if (sessionKeyValue!=null) {
			if ("null".equals(sessionKeyValue)) {
				sessionKeyValue=null;
			}
			session.put("onlyIfSessionKey", sessionKeyValue);
		}
		assertEquals(expected, pipe.skipPipe(null, session));
	}


	public static Stream<Arguments> testSkipOnUnlessSessionKey() {
		return Stream.of(
				arguments(Message.nullMessage(), false),
				arguments(null, false),
				arguments("null", false),
				arguments("a", true)
		);
	}

	@ParameterizedTest
	@MethodSource
	public void testSkipOnUnlessSessionKey(Object sessionKeyValue, boolean expected) throws Exception {
		pipe.setUnlessSessionKey("unlessSessionKey");
		configureAndStartPipe();
		if (sessionKeyValue!=null) {
			if ("null".equals(sessionKeyValue)) {
				sessionKeyValue=null;
			}
			session.put("unlessSessionKey", sessionKeyValue);
		}
		assertEquals(expected, pipe.skipPipe(null, session));
	}
}
