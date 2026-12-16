package org.frankframework.runner;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.PrintWriter;
import java.io.Serializable;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import jakarta.servlet.ServletContext;

import org.apache.activemq.artemis.core.config.Configuration;
import org.apache.activemq.artemis.core.config.impl.ConfigurationImpl;
import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.Layout;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.apache.logging.log4j.io.IoBuilder;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.springframework.context.ConfigurableApplicationContext;

import lombok.extern.log4j.Log4j2;

import org.frankframework.configuration.IbisContext;
import org.frankframework.larva.LarvaConfig;
import org.frankframework.larva.LarvaLogLevel;
import org.frankframework.larva.LarvaTool;
import org.frankframework.larva.Scenario;
import org.frankframework.larva.ScenarioRunner;
import org.frankframework.larva.Step;
import org.frankframework.larva.TestRunStatus;
import org.frankframework.larva.output.LarvaWriter;
import org.frankframework.larva.output.PlainTextScenarioOutputRenderer;
import org.frankframework.lifecycle.FrankApplicationInitializer;
import org.frankframework.util.AppConstants;
import org.frankframework.util.DateFormatUtils;
import org.frankframework.util.TimeProvider;

/**
 * Attempt to run Larva tests in the Maven build.
 *
 * There are some issues -- some tests fail unexpectedly, whereas they do not fail when running
 * in a normal AppServer environment.
 *
 * Therefore, it will not fail the build and run only to provide extra coverage-reporting.
 *
 */
@Tag("larva")
@Log4j2
public class RunLarvaTests {
	private static final Logger stdOut = LogManager.getLogger("stdout"); // Console appender

	public static final LarvaLogLevel LARVA_LOG_LEVEL = LarvaLogLevel.WRONG_PIPELINE_MESSAGES_PREPARED_FOR_DIFF;
	public static final Set<String> IGNORED_SCENARIOS = Set.of(
			// These scenarios might fail (!!because of classpath issues!!), mostly in Maven builds, some in IntelliJ builds
			"Base64Pipe/scenario01", // Warning: Could not find file C:\Data\Git\IAF2\test\file.txt to copy.
			"Base64Pipe/scenario02", // Warning: Could not find file C:\Data\Git\IAF2\test\file.pdf to copy.
			"FileSender/scenario01",
			"LadybugIntegration/scenario02",
			"ManagedFileHandler/scenario01",
			"ManagedFileHandler/scenario02",
			"WebServiceListenerSender/scenario11b",
			"WebServiceListenerSender/scenario11c",
			"WebServiceListenerSender/scenario11d",
			"WsdlGeneratorPipe/scenario01",
			"WsdlGeneratorPipe/scenario02",
			"WsdlGeneratorPipe/scenario03",
			"FxF3/scenario11",
			"FxF3/scenario12"
			);

	@Nullable
	private static ConfigurableApplicationContext parentContext;
	@Nullable
	private static ConfigurableApplicationContext applicationContext;
	@Nullable
	private static IbisContext ibisContext;
	@Nullable
	private static EmbeddedActiveMQ jmsServer;

	@SuppressWarnings("NullAway.Init")
	private LarvaTool larvaTool;
	@SuppressWarnings("NullAway.Init")
	private ScenarioRunner scenarioRunner;
	@SuppressWarnings("NullAway.Init")
	private String scenarioRootDir;
	@SuppressWarnings("NullAway.Init")
	private LarvaWriter larvaWriter;
	@SuppressWarnings("NullAway.Init")
	private JUnitScenarioOutputRenderer testExecutionObserver;

	/**
	 * Since we don't use @SpringBootApplication, we can't use @SpringBootTest here and need to manually configure the application
	 */
	@BeforeAll
	static void setupBeforeAll() throws Exception {
		FrankApplication frankApplication = IafTestInitializer.configureApplication("NARAYANA", null, "inmem");
		jmsServer = configureEmbeddedJmsServer(frankApplication.getProjectDir());

		// Ladybug is called from a Larva scenario (using LadybugPipe) and needs to find and execute the *.report.xml files
		System.setProperty("ibistesttool.directory", "src/test/testtool");

		// This ApplicationContext doesn't have the database, so we cannot use it for the Larva Tests...
		parentContext = frankApplication.run();
		ServletContext servletContext = parentContext.getBean(ServletContext.class);

		// We need to get the IbisContext from the ServletContext, since from this one we can get the ApplicationContext that has the database.
		ibisContext = FrankApplicationInitializer.getIbisContext(servletContext);
		applicationContext = ibisContext.getApplicationContext();

		// For WSDL Generator tests, this property needs to be unset from the value it gets from core/src/test/resources/DeploymentSpecifics.properties
		// However, as it's set via DeploymentSpecifics we cannot just clear or remove it, so we have to set it to blanks in the System properties which take preference over DeploymentSpecifics
		System.setProperty("wsdl.soapAction", "");

		assertTrue(frankApplication.isRunning());
		await().pollInterval(5, TimeUnit.SECONDS)
				.atMost(Duration.ofMinutes(5))
				.until(frankApplication::hasStarted);
	}

	private static EmbeddedActiveMQ configureEmbeddedJmsServer(Path projectDir) throws Exception {
		// NB: Currently with current ActiveMQ Artemis releases the in-memory broker is not compatible with JDK23 and above.
		// See: https://issues.apache.org/jira/browse/ARTEMIS-4975, https://issues.apache.org/jira/browse/ARTEMIS-5711
		// However work is underway to fix this in an upcoming release, probably before we are ready to release F!F 10.0 and move to JDK25.
		log.info("Starting in-memory Artemis message broker");
		String jmsDataDir = FrankApplication.getLogDir(projectDir) + "/ArtemisMQ";
		FileUtils.deleteDirectory(new File(jmsDataDir));

		Configuration artemisJmsConfig = new ConfigurationImpl();
		artemisJmsConfig.addAcceptorConfiguration("in-vm", "vm://0")
				.addAcceptorConfiguration("amqp", "tcp://localhost:5672?sslEnabled=false&transport.trustAll=true&transport.verifyHost=false")
				.setSecurityEnabled(false)
				.setName("ArtemisJmsServer-Larva")
				.setBindingsDirectory(jmsDataDir + "/bindings")
				.setJournalDirectory(jmsDataDir + "/journal")
				.setLargeMessagesDirectory(jmsDataDir + "/largemessages")
				.setMaxDiskUsage(100) // 90
				.setJMXManagementEnabled(false)
				.setMessageCounterEnabled(false)
				.setMqttSubscriptionPersistenceEnabled(false)
				.setGlobalMaxSizePercentOfJvmMaxMemory(70) // 50
		;

		EmbeddedActiveMQ embeddedServer = new EmbeddedActiveMQ();
		embeddedServer.setConfiguration(artemisJmsConfig);
		embeddedServer.start();
		log.info("Started embedded in-memory Artemis message broker");
		return embeddedServer;
	}

	@BeforeEach
	void setupBeforeEach() {
		larvaTool = LarvaTool.createInstance(applicationContext);

		LarvaConfig larvaConfig = larvaTool.getLarvaConfig();
		larvaConfig.setTimeout(10_000);
		larvaConfig.setLogLevel(LARVA_LOG_LEVEL);
		larvaConfig.setMultiThreaded(false);

		PrintWriter logger = IoBuilder.forLogger(stdOut).setLevel(Level.DEBUG).buildPrintWriter();

		larvaWriter = new LarvaWriter(larvaConfig, logger);
		larvaTool.setWriter(larvaWriter);
		testExecutionObserver = new JUnitScenarioOutputRenderer(larvaWriter);
	}

	@AfterEach
	void tearDownAfterEach() {
		testExecutionObserver.close();
	}

	@AfterAll
	static void tearDown() {
		FrankApplication.exit(parentContext);

		applicationContext = null;
		ibisContext = null;
		if (jmsServer != null) {
			try {
				jmsServer.stop();
			} catch (Exception e) {
				log.error("error while stopping embedded JMS server", e);
			}
			jmsServer = null;
		}

		// Make sure to clear the app constants as well
		AppConstants.removeInstance();

		// Clear system properties we've set, or caused to be set by IafTestInitializer
		System.clearProperty("wsdl.soapAction");
		System.clearProperty("active.storedProcedureTests");
		System.clearProperty("jdbc.dbms.default");
		System.clearProperty("active.jms");
		System.clearProperty("jms.provider.default");
		System.clearProperty("jms.connectionfactory.qcf.inmem");
		System.clearProperty("jms.destination.suffix");
	}

	/**
	 * This should create Dynamic tests for JUnit to run. However the dynamic tests are not properly
	 * reported on by Surefire, although Surefire does execute them.
	 *
	 * Another issue is that over half the Larva scenarios fails even though I see no reason why they
	 * would fail. Running all scenarios at once by passing the scenario-directoy to the LarvaTool, most
	 * scenarios do run. I don't yet see the principle difference in environment that makes them fail here.
	 *
	 */
	@TestFactory
	Stream<DynamicNode> larvaTests() {
		assertTrue(applicationContext.isRunning());
		TestRunStatus testRunStatus = larvaTool.createTestRunStatus();
		scenarioRootDir = testRunStatus.initScenarioDirectories();
		scenarioRunner = larvaTool.createScenarioRunner(testExecutionObserver, testRunStatus);

		testRunStatus.readScenarioFiles(larvaTool.getScenarioLoader());
		List<Scenario> allScenarios = testRunStatus.getScenariosToRun(larvaTool.getLarvaConfig().getActiveScenariosDirectory());
		assertFalse(allScenarios.isEmpty(), () -> "Did not find any scenario-files in scenarioRootDir [%s]!".formatted(scenarioRootDir));
		stdOut.info("Creating JUnit tests from {} scenarios loaded from [{}]", allScenarios.size(), scenarioRootDir);
		return createScenarios(scenarioRootDir, "", allScenarios);
	}

	private @NonNull Stream<DynamicNode> createScenarioContainer(@NonNull String baseFolder, Map.@NonNull Entry<String, List<Scenario>> scenarioFolder) {
		String scenarioFolderName = scenarioFolder.getKey();
		if (StringUtils.isBlank(scenarioFolderName)) {
			return createScenarios(baseFolder, scenarioFolderName, scenarioFolder.getValue());
		}
		return Stream.of(DynamicContainer.dynamicContainer(scenarioFolderName, new File(baseFolder, scenarioFolderName).toURI(), createScenarios(baseFolder, scenarioFolderName, scenarioFolder.getValue())));
	}

	private @NonNull Stream<DynamicNode> createScenarios(@NonNull String baseFolder, @NonNull String subFolder, @NonNull List<Scenario> scenarioFiles) {
		String commonFolder = StringUtils.isBlank(subFolder) ? baseFolder : Paths.get(baseFolder, subFolder).toString();
		Map<String, List<Scenario>> scenariosByFolder = ScenarioRunner.groupScenariosByFolder(scenarioFiles, commonFolder);

		if (scenariosByFolder.size() == 1) {
			return scenarioFiles.stream()
					.map(this::convertLarvaScenarioToTest);
		} else {
			return scenariosByFolder.entrySet()
					.stream()
					.sorted(Map.Entry.comparingByKey())
					.flatMap((Map.Entry<String, List<Scenario>> nestedSubFolder) -> createScenarioContainer(commonFolder, nestedSubFolder));
		}
	}

	private DynamicTest convertLarvaScenarioToTest(Scenario scenario) {
		// Scenario name always computed from the scenario root dir to be understandable without context of immediate parent
		String scenarioName = scenario.getName();
		return DynamicTest.dynamicTest(
				scenarioName, scenario.getScenarioFile().toURI(), () -> {
					stdOut.info("Running scenario: [{}]", scenarioName);
					String scenarioResultMessage = scenarioRunner.runOneFile(scenario, true);
					larvaWriter.flush();

					assumeTrue(scenarioResultMessage == null || !IGNORED_SCENARIOS.contains(scenarioName), () -> "Ignoring failure of Blacklisted Scenario: [" + scenarioName + "]");
					assertNull(scenarioResultMessage, () -> "Scenario failed: [" + scenarioName + "] gave result : " + scenarioResultMessage + "; scenario output:\n" + String.join("\n", testExecutionObserver.getScenarioOutput()));
				}
		);
	}

	@Test
	@Disabled("Run Larva test scenarios individually now")
	void runLarvaTests() {
		assertTrue(applicationContext.isRunning());
		LarvaConfig larvaConfig = larvaTool.getLarvaConfig();
		larvaConfig.setLogLevel(LarvaLogLevel.SCENARIO_FAILED);

		long start = System.currentTimeMillis();
		TestRunStatus result = larvaTool.runScenarios(larvaTool.getActiveScenariosDirectory(), testExecutionObserver, larvaWriter);
		long end = System.currentTimeMillis();
		stdOut.info("Scenarios executed; duration: {}ms", end - start);

		if (result.getScenariosFailedCount() > 0) {
			stdOut.info("[{}] Larva tests failed, duration: {}ms", result.getScenariosFailedCount(), end - start);
		} else {
			stdOut.info("All [{}] Larva tests succeeded in {}ms", result.getScenarioExecuteCount(), end - start);
		}

		// About 15 to 18 scenarios will fail because the environment is not set up entirely correct. Do not fail the build because of that, still get the extra coverage.
//		assertEquals(0, result, () -> "Error in LarvaTool scenarios, %d scenarios failed. Duration: %dms; %n%n%s".formatted(result, end - start, larvaOutput));
	}

	public static class JUnitScenarioOutputRenderer extends PlainTextScenarioOutputRenderer implements AutoCloseable {

		private final LarvaLogAppender larvaLogAppender = newLogBuilder().build("org.frankframework");
		private final List<String> scenarioOutput = new ArrayList<>();
		private Scenario currentScenario;

		public JUnitScenarioOutputRenderer(LarvaWriter out) {
			super(out);
		}

		@Override
		public void close() {
			larvaLogAppender.close();
			scenarioOutput.clear();
		}

		private String now() {
			return DateFormatUtils.format(TimeProvider.now(), DateFormatUtils.FULL_ISO_TIMESTAMP_WITH_TZ_FORMATTER) + " ";
		}

		@Override
		public void startScenario(TestRunStatus testRunStatus, Scenario scenario) {
			scenarioOutput.clear();
			currentScenario = scenario;
			scenarioOutput.add(now() + "Starting " + scenario.getName());
			super.startScenario(testRunStatus, scenario);
		}

		@Override
		public void finishScenario(TestRunStatus testRunStatus, Scenario scenario, int scenarioResult, String scenarioResultMessage) {
			scenarioOutput.add(now() + scenarioResultMessage);
			currentScenario = null;
			super.finishScenario(testRunStatus, scenario, scenarioResult, scenarioResultMessage);
		}

		@Override
		public void startStep(TestRunStatus testRunStatus, Scenario scenario, Step step) {
			scenarioOutput.add(now() + "Starting " + step.getDisplayName());
			super.startStep(testRunStatus, scenario, step);
		}

		@Override
		public void finishStep(TestRunStatus testRunStatus, Scenario scenario, Step step, int stepResult, String stepResultMessage) {
			scenarioOutput.add(now() + stepResultMessage);
			super.finishStep(testRunStatus, scenario, step, stepResult, stepResultMessage);
		}

		@Override
		public void stepMessage(Scenario scenario, Step step, String description, String stepMessage) {
			scenarioOutput.add(now() + step.getDisplayName() + " " + description + " " + stepMessage);
			super.stepMessage(scenario, step, description, stepMessage);
		}

		@Override
		public void stepMessageFailed(Scenario scenario, Step step, String description, String stepExpectedResultMessage, String stepExpectedResultMessagePreparedForDiff, String stepActualResultMessage, String stepActualResultMessagePreparedForDiff) {
			scenarioOutput.add(now() + step.getDisplayName() + " failed\nExpected:\n" + stepExpectedResultMessagePreparedForDiff + "\n\nActual:\n" + stepActualResultMessagePreparedForDiff + "\n");
			super.stepMessageFailed(scenario, step, description, stepExpectedResultMessage, stepExpectedResultMessagePreparedForDiff, stepActualResultMessage, stepActualResultMessagePreparedForDiff);
		}

		public List<String> getScenarioOutput() {
			return scenarioOutput;
		}

		private <B extends AppenderBuilder<B>> B newLogBuilder() {
			return new AppenderBuilder<B>().asBuilder().setName("LarvaTest-Log-Appender");
		}

		private class AppenderBuilder<B extends LarvaLogAppender.Builder<B>> extends AbstractAppender.Builder<B> {

			public LarvaLogAppender build(String loggerName) {
				PatternLayout layout = PatternLayout.newBuilder().setPattern("[%t] %-5level %logger{36} - %msg %xEx{short}").build();
				setLayout(layout);

				LarvaLogAppender appender = new LarvaLogAppender(getName(), getFilter(), getOrCreateLayout());
				appender.minLogLevel = Level.DEBUG;
				var logger = getLogger(loggerName);
				logger.addAppender(appender);
				logger.setLevel(Level.DEBUG);
				return appender;
			}

			private static org.apache.logging.log4j.core.Logger getLogger(String loggerName) {
				return (org.apache.logging.log4j.core.Logger) LogManager.getLogger(loggerName);
			}
		}
		private class LarvaLogAppender extends AbstractAppender implements AutoCloseable {
			private Level minLogLevel = Level.DEBUG;


			private LarvaLogAppender(String name, Filter filter, Layout<? extends Serializable> layout) {
				super(name, filter, layout, false, null);
				start();
			}

			@Override
			public void close() {
				removeAppender(LarvaLogAppender.this);
			}

			@Override
			public void append(LogEvent logEvent) {
				if (currentScenario == null || this.minLogLevel != null && !logEvent.getLevel().isMoreSpecificThan(this.minLogLevel)) {
					return;
				}
				scenarioOutput.add(now() + "   LOG   " + this.toSerializable(logEvent).toString().trim());
			}

			private void removeAppender(LarvaLogAppender appender) {
				var logger = getRootLogger();
				logger.removeAppender(appender);
			}
			private static org.apache.logging.log4j.core.Logger getRootLogger() {
				return (org.apache.logging.log4j.core.Logger) LogManager.getRootLogger();
			}
		}
	}
}
