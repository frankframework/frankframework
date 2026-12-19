package org.frankframework.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URL;
import java.util.Enumeration;
import java.util.Properties;
import java.util.Vector;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class AppConstantsTest {
	private final Logger log = LogManager.getLogger(this);

	private ClassLoaderMock classLoader;
	private AppConstants constants;
	private final ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();

	@BeforeEach
	void setUp() {
		classLoader = new ClassLoaderMock(contextClassLoader, false);
		constants = AppConstants.getInstance(classLoader);
	}

	@AfterEach
	void tearDown() {
		AppConstants.removeInstance(classLoader);
	}

	@Test
	void onlyInAppConstants() {
		assertEquals("1", constants.getProperty("only.in.appconstants"));
	}

	@Test
	void onlyInDeploymentSpecifics() {
		assertEquals("2", constants.getProperty("only.in.deploymentspecifics"));
	}

	@Test
	void overwriteInDeploymentSpecifics() {
		assertEquals("2", constants.getProperty("overwrite.in.deploymentspecifics"));
	}

	@Test
	void onlyInDeploymentSpecificsParent() {
		assertEquals("3", constants.getProperty("only.in.deploymentspecifics.parent"));
	}

	@Test
	void overwriteInDeploymentSpecificsParent() {
		assertEquals("3", constants.getProperty("overwrite.in.deploymentspecifics.parent"));
	}

	@Test
	void onlyInBuildInfo() {
		assertEquals("4", constants.getProperty("only.in.buildinfo"));
	}

	@Test
	void overwriteInBuildInfo() {
		assertEquals("4", constants.getProperty("overwrite.in.buildinfo"));
	}

	@Test
	void checkPersistence() {
		AppConstants constants1 = AppConstants.getInstance(classLoader);
		constants1.setProperty("constants1", "1");
		AppConstants constants2 = AppConstants.getInstance(classLoader);
		constants2.setProperty("constants2", "2");
		AppConstants constants3 = AppConstants.getInstance(classLoader);
		constants3.setProperty("constants3", "3");

		assertSame(constants, constants1, "Singleton instance is not identical");
		assertSame(constants2, constants3, "Singleton instance is not identical");

		assertEquals("1", constants.get("constants1"));
		assertEquals("2", constants.get("constants2"));
		assertEquals("3", constants.get("constants3"));
	}

	@Test
	void removeInstance() {
		AppConstants old = AppConstants.getInstance();
		old.setProperty("dummy-key", "1");
		AppConstants.removeInstance();

		assertFalse(AppConstants.getInstance().containsValue("dummy-key"), "should not contain key [dummy-key]");
	}

	@Test
	void removeInstanceWithClassLoader() {
		assertEquals("3", constants.getProperty("only.in.deploymentspecifics.parent"));
		AppConstants.removeInstance(classLoader);

		constants = AppConstants.getInstance(new ClassLoaderMock(contextClassLoader, true));

		assertEquals("changed", constants.getProperty("only.in.deploymentspecifics.parent"));
	}

	@Test
	void callGetInstanceWithoutClassLoader() {
		assertThrows(IllegalStateException.class, () -> AppConstants.getInstance(null));
	}

	@Test
	void callRemoveInstanceWithoutClassLoader() {
		assertThrows(IllegalStateException.class, () -> AppConstants.removeInstance(null));
	}

	@Test
	void callUnresolvedProperty() {
		assertEquals("${resolve.me}", constants.getUnresolvedProperty("unresolved.property"));
	}

	@Test
	void callResolvedProperty() {
		assertEquals("123", constants.getProperty("unresolved.property"));
	}

	@Test
	void callNonExistingProperty() {
		assertNull(constants.getProperty("i.dont.exist"));
	}

	@Test
	void setRuntimePropertyThroughPut() {
		// Remove the default instance
		AppConstants.removeInstance();
		// Create a new one and set a property on the newly created instance
		AppConstants appConstants = AppConstants.getInstance();
		appConstants.setProperty("dummyConstant", "2.7");
		// Retrieve the property through a different instance
		assertNotEquals("2.7", constants.get("dummyConstant"));
	}

	@Test
	void setRuntimePropertyThroughSetProperty() {
		// Remove the default instance
		AppConstants.removeInstance();
		// Create a new one and set a property on the newly created instance
		AppConstants.getInstance().setProperty("dummyConstant2", "2.8");
		// Retrieve the property through a different instance
		assertNotEquals("2.8", constants.get("dummyConstant2"));
	}

	@Test
	void setRuntimePropertyThroughSetGlobalProperty() {
		// Set as global property
		AppConstants.setGlobalProperty("dummyConstant3", "2.9");
		// Retrieve the property through the instance
		assertEquals("2.9", constants.get("dummyConstant3"));
		// Remove the default instance
		AppConstants.removeInstance();
		// Retrieve through a new instance
		assertEquals("2.9", AppConstants.getInstance().get("dummyConstant3"));
	}

	@Test
	void setAndGetStringProperty() {
		constants.setProperty("property.type.string", "string");
		assertEquals("string", constants.getString("property.type.string", ""));
	}

	@Test
	void setAndGetBooleanProperty() {
		constants.setProperty("property.type.boolean", "true");
		assertTrue(constants.getBoolean("property.type.boolean", false));
	}

	@Test
	void setAndGetIntProperty() {
		constants.setProperty("property.type.int", "123");
		assertEquals(123, constants.getInt("property.type.int", 0));
	}

	@Test
	void setAndGetLongProperty() {
		constants.setProperty("property.type.long", "123");
		assertEquals(123, constants.getLong("property.type.long", 0));
	}

	@Test
	void setAndGetDoubleProperty() {
		constants.setProperty("property.type.double", "123.456");
		assertEquals(123.456, constants.getDouble("property.type.double", 0.0), 0);
	}

	@Test
	void testUtf8EncodedPropertyFile() {
		assertEquals("‘’", constants.getProperty("encoding.utf8"));
	}

	@Test
	void testSubAppConstants() {
		Properties propertiesStartingWithConfigurations = AppConstants.getAppConstants("test.basekey");
		assertEquals("3", propertiesStartingWithConfigurations.getProperty("test.basekey.prop3"));
	}

	@Test
	void testSubAppConstantsWithDotSuffix() {
		Properties propertiesStartingWithConfigurations = AppConstants.getAppConstants("test.basekey.");
		assertEquals("3", propertiesStartingWithConfigurations.getProperty("test.basekey.prop3"));
	}

	@Test
	public void subAppConstantsLeaveOutSystemPropertiesWhenAskedTo() {
		System.setProperty("test.basekey.fromSystemProperty", "value");
		try {
			Properties withoutSystemProperties = AppConstants.getAppConstants("test.basekey", false, false);

			assertEquals("3", withoutSystemProperties.getProperty("test.basekey.prop3"));
			assertFalse(withoutSystemProperties.containsKey("test.basekey.fromSystemProperty"));
		} finally {
			System.clearProperty("test.basekey.fromSystemProperty");
		}
	}

	private class ClassLoaderMock extends ClassLoader {
		private final boolean simulateReload;

		public ClassLoaderMock(ClassLoader parent, boolean simulateReload) {
			super(parent);
			this.simulateReload = simulateReload;
		}

		@Override
		public URL getResource(String name) {
			// Should never be called by AppConstants!
			throw new IllegalStateException("fail");
		}

		@Override
		public Enumeration<URL> getResources(String name) {
			Vector<URL> urls = new Vector<>();
			String nameToUse = name;

			URL file = getParent().getResource("AppConstants/"+nameToUse);
			log.debug("trying to find file [{}] URL [{}]", name, file);
			if(file == null) {
				throw new IllegalStateException("could not locate resource [AppConstants/"+nameToUse+"]");
			}
			urls.add(file);

			if("DeploymentSpecifics.properties".equals(name)) {
				if(simulateReload) {
					nameToUse = "OtherSpecifics.properties";
				}

				URL parent = getParent().getResource("AppConstants/ParentClassLoader/"+nameToUse);
				if(parent == null) {
					throw new IllegalStateException("could not locate resource [AppConstants/ParentClassLoader/"+nameToUse+"]");
				}
				urls.add(parent);
			}

			return urls.elements();
		}
	}
}
