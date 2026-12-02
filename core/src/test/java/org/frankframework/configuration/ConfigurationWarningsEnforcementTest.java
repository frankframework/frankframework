package org.frankframework.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.util.SetSystemProperty;

import org.frankframework.testutil.JunitTestClassLoaderWrapper;
import org.frankframework.util.AppConstants;

@Tag("slow")
@SuppressWarnings("deprecation") // Suppress deprecation-warnings on AppConstants.put(...)
public class ConfigurationWarningsEnforcementTest {

	public static final String CONFIG_NAME = "config1";
	public static final String ADAPTER_NAME = "Adapt1";
	private AppConstants appConstants;


	@BeforeEach
	public void setup() {
		AppConstants.removeInstance();
		appConstants = AppConstants.getInstance();

		addConfiguration(appConstants, CONFIG_NAME);
	}

	@AfterEach
	public void tearDown() {
		AppConstants.removeInstance();
	}

	private void addConfiguration(AppConstants appConstants, String configName) {
		String directory = JunitTestClassLoaderWrapper.getTestClassesLocation()+"Configuration/ConfigurationWithWarnings/" + configName;

		appConstants.put("configurations." + configName + ".basePath", ".");
		appConstants.put("configurations." + configName + ".directory", directory);
		appConstants.put("configurations." + configName + ".classLoaderType", "DirectoryClassLoader");

		String origConfigNames = appConstants.get("configurations.names");
		String configNames = (origConfigNames == null || origConfigNames.equals("{instance.name}") ? "" : origConfigNames + ",") + configName;
		appConstants.put("configurations.names", configNames);
	}

	@Test
	public void testConfigurationWarningsNotEnforced() {
		// The configuration will raise an unsafeAttribute warning which is not suppressed, not enforced
		appConstants.put(ConfigurationWarnings.ENFORCE_WARNINGS_KEY, "filesystem.rootContainment,xsd.error");

		try (IbisContextTest.IbisTestContext ibisContext = new IbisContextTest.IbisTestContext()) {

			ibisContext.init();
			assertConfigurationWithWarnings(ibisContext, CONFIG_NAME, true);
		}
	}

	@Test
	@SetSystemProperty(key="warnings.suppress.unsafeAttribute." + ADAPTER_NAME, value="true") // Must set this via System Properties so it shows in Configuration specific properties for this test only
	public void testConfigurationWarningsEnforcedButSuppressed() {
		// The configuration will raise an unsafeAttribute warning which is suppressed, so not enforced
		appConstants.put(ConfigurationWarnings.ENFORCE_WARNINGS_KEY, "filesystem.rootContainment,xsd.error,unsafeAttribute");
		appConstants.put(SuppressKey.UNSAFE_ATTRIBUTE.getKey() + "." + ADAPTER_NAME, "true");

		try (IbisContextTest.IbisTestContext ibisContext = new IbisContextTest.IbisTestContext()) {

			ibisContext.init();
			assertConfigurationNoWarnings(ibisContext, CONFIG_NAME, true);
		}
	}

	@Test
	public void testConfigurationWarningsEnforcedGlobally() {
		// The configuration will raise an unsafeAttribute warning which is enforced
		appConstants.put(ConfigurationWarnings.ENFORCE_WARNINGS_KEY, "filesystem.rootContainment,xsd.error,unsafeAttribute");

		try (IbisContextTest.IbisTestContext ibisContext = new IbisContextTest.IbisTestContext()) {

			ibisContext.init();

			assertConfigurationWithWarnings(ibisContext, CONFIG_NAME, false);
		}
	}

	@Test
	public void testConfigurationWarningsEnforcedPerConfiguration() {
		// The configuration will raise an unsafeAttribute warning which is enforced via configuration-specific properties
		appConstants.put(ConfigurationWarnings.ENFORCE_WARNINGS_KEY, "filesystem.rootContainment,xsd.error");

		addConfiguration(appConstants, "config2");

		try (IbisContextTest.IbisTestContext ibisContext = new IbisContextTest.IbisTestContext()) {

			ibisContext.init();

			assertConfigurationWithWarnings(ibisContext, CONFIG_NAME, true);
			assertConfigurationWithWarnings(ibisContext, "config2", false);
		}
	}

	private static void assertConfigurationWithWarnings(IbisContextTest.IbisTestContext ibisContext, String configName, boolean expectConfigured) {
		Configuration configuration = ibisContext.getIbisManager().getConfiguration(configName);
		assertThat(configuration).describedAs("Configuration [" + configName + "] should be found").isNotNull();
		assertThat(configuration.isConfigured()).describedAs("Configuration configured-state should be " + expectConfigured).isEqualTo(expectConfigured);

		ConfigurationWarnings configurationWarnings = configuration.getConfigurationWarnings();
		assertThat(configurationWarnings).describedAs("Configuration should have ConfigurationWarnings bean").isNotNull();
		assertThat(configurationWarnings.getWarnings())
				.isNotEmpty()
				.anySatisfy(warning -> assertThat(warning).contains("[allowedParameters]"))
		;
	}

	@SuppressWarnings("SameParameterValue")
	private static void assertConfigurationNoWarnings(IbisContextTest.IbisTestContext ibisContext, String configName, boolean expectConfigured) {
		Configuration configuration = ibisContext.getIbisManager().getConfiguration(configName);
		assertThat(configuration).describedAs("Configuration [" + configName + "] should be found").isNotNull();
		assertThat(configuration.isConfigured()).describedAs("Configuration configured-state should be " + expectConfigured).isEqualTo(expectConfigured);

		ConfigurationWarnings configurationWarnings = configuration.getConfigurationWarnings();
		assertThat(configurationWarnings).describedAs("Configuration should have ConfigurationWarnings bean").isNotNull();
		assertThat(configurationWarnings.getWarnings())
				.isNotEmpty()
				.noneSatisfy(warning -> assertThat(warning).contains("[allowedParameters]"))
		;
	}

}
