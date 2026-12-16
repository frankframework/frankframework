/*
   Copyright 2026 WeAreFrank!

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
package org.frankframework.larva.log;

import java.io.Serializable;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.Layout;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.jspecify.annotations.NonNull;

public class LogCollector extends AbstractAppender implements AutoCloseable {

	private final @NonNull Logger logger;
	private final @NonNull Level minLogLevel;
	private final @NonNull LogHandler logHandler;

	private LogCollector(@NonNull Logger logger, @NonNull LogHandler logHandler, @NonNull Level minLogLevel, String name, Filter filter, Layout<? extends Serializable> layout) {
		super(name, filter, layout, false, null);
		this.minLogLevel = minLogLevel;
		this.logHandler = logHandler;
		this.logger = logger;
		start();
	}

	@Override
	public void append(@NonNull LogEvent event) {
		if (event.getLevel().isMoreSpecificThan(this.minLogLevel)) {
			logHandler.addLogLine(event, () -> toSerializable(event).toString().trim());
		}
	}

	@Override
	public void close() {
		removeAppender(logger, this);
		stop();
	}

	private static void removeAppender(@NonNull Logger logger, @NonNull LogCollector appender) {
		logger.removeAppender(appender);
	}

	public static <B extends Builder<B>> B newBuilder() {
		return new Builder<B>().asBuilder().setName("Larva-Log-Appender");
	}

	public static class Builder<B extends Builder<B>> extends AbstractAppender.Builder<B> {
		private @NonNull Level minLogLevel = Level.DEBUG;
		private LogHandler logHandler;

		public B minLogLevel(Level minLogLevel) {
			this.minLogLevel = minLogLevel;
			return asBuilder();
		}

		public B logHander(LogHandler logHandler) {
			this.logHandler = logHandler;
			return asBuilder();
		}

		public LogCollector build() {
			return build(getRootLogger());
		}

		public LogCollector build(String logger) {
			return build(getLogger(logger));
		}

		public LogCollector build(Logger logger) {
			if (logHandler == null) {
				throw new IllegalStateException("LogHandler not set");
			}
			LogCollector collector = new LogCollector(logger, logHandler, minLogLevel, getName(), getFilter(), getOrCreateLayout());
			logger.addAppender(collector);
			return collector;
		}

		@Override
		public Layout<? extends Serializable> getOrCreateLayout() {
			if (getLayout() == null) {
				PatternLayout layout = PatternLayout.newBuilder()
						.setPattern("[%t] %-5level %logger{36} - %msg %xEx{full}")
						.setDisableAnsi(true)
						.build();
				setLayout(layout);
				return layout;
			}
			return super.getOrCreateLayout();
		}

		private static Logger getRootLogger() {
			return (Logger) LogManager.getRootLogger();
		}

		private static Logger getLogger(String loggerName) {
			return (Logger) LogManager.getLogger(loggerName);
		}
	}
}
