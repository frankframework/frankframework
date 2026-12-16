/*
   Copyright 2013, 2016 Nationale-Nederlanden, 2020-2026 WeAreFrank!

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
package org.frankframework.senders;

import java.util.concurrent.Phaser;

import io.micrometer.core.instrument.DistributionSummary;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;

import org.frankframework.core.AbstractRequestReplyExecutor;
import org.frankframework.core.ISender;
import org.frankframework.core.PipeLineSession;
import org.frankframework.receivers.ResourceLimiter;
import org.frankframework.stream.Message;

@Log4j2
public class ParallelSenderExecutor extends AbstractRequestReplyExecutor {
	private final ISender sender;
	@Getter private final PipeLineSession session;
	private final PipeLineSession originalSession;
	private final boolean shouldCloseSession;
	private final boolean shouldUseSessionCopy;
	@Setter private ResourceLimiter threadLimiter; // support limiting the number of threads processing in parallel
	@Setter private Phaser guard; // support waiting for all threads to end
	private final DistributionSummary summary;
	private @Getter long duration;

	/**
	 * Create instance of executor for ParallelSender. Executes a {@link ISender} in separate thread.
	 * @param sender Sender to call
	 * @param message Input message for the sender; be aware of possible thread synchronisation issues.
	 * @param session Session to use for invoking the Sender. If the session instance is shared with other threads, pass {@code shouldUseSessionCopy=true}
	 * @param shouldCloseSession If session is unique for this sender and should be closed, pass {@code true}. The session will be closed after the Sender has finished.
	 *                           Cannot be {@code true} when {@code shouldUseSessionCopy} is also {@code true}.
	 * @param shouldUseSessionCopy If the session is shared with other threads, pass {@code true} and the session will be copied. Any changes made to the session
	 *                             in execution of the sender will be copied back to the original session after the sender has finished.
	 * @param summary {@link DistributionSummary} for metrics, to record the duration of sender-execution
	 */
	public ParallelSenderExecutor(ISender sender, Message message, PipeLineSession session, boolean shouldCloseSession, boolean shouldUseSessionCopy, DistributionSummary summary) {
		super();
		if (shouldCloseSession && shouldUseSessionCopy) {
			throw new IllegalArgumentException("Cannot create ParallelSenderExecutor when [shouldCloseSession] and [shouldUseSessionCopy] are both true.");
		}
		this.sender = sender;
		this.shouldCloseSession = shouldCloseSession;
		this.shouldUseSessionCopy = shouldUseSessionCopy;
		request = message;
		this.session = shouldUseSessionCopy ? new PipeLineSession(session) : session;
		this.originalSession = session;
		this.summary = summary;
	}

	@Override
	@SuppressWarnings("java:S1181")
	public void run() {
		log.debug("executing sender [{}]", sender::getName);

		try {
			long startTime = System.currentTimeMillis();
			try {
				reply = sender.sendMessage(request, session);
			} catch (Throwable tr) {
				throwable = tr;
				log.warn("SenderExecutor caught exception", tr);
			}
			long endTime = System.currentTimeMillis();
			duration = endTime - startTime;
			summary.record(duration);
		} finally {
			if (shouldUseSessionCopy) {
				// Copy back modifications from session to original session in case any sender has returned session keys
				synchronized (originalSession) {
					log.debug("parallel sender session: {}, merging into original session: {}", session, originalSession);
					session.mergeToParentSession("*", originalSession);
					log.debug("original session after merge: {}", originalSession);
				}
				// Now close the copy but not the original
				session.close();
			} else if (shouldCloseSession) {
				// session and original session are same, so close only one of them
				originalSession.close();
			}
			if (threadLimiter != null) {
				threadLimiter.release();
				log.debug("Released this limiter, available permits: {}", threadLimiter.availablePermits());
			}
			if (guard != null) {
				guard.arrive();
				log.debug("Arrived sender, remaining senders: {}", guard.getUnarrivedParties());
			}
		}
	}

}
