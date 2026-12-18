package org.frankframework.resourcelocator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Driver;
import java.util.Properties;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import lombok.Getter;
import lombok.Setter;

class ObjectCreatorTest {

	private static final String URL = "dummy://localhost:1234";
	private static final String H2_URL = "jdbc:h2:mem:ObjectCreatorTest";

	private ObjectCreator objectCreator;

	@BeforeEach
	void setUp() {
		objectCreator = new ObjectCreator();
	}

	// ---- Validation ----

	@ParameterizedTest
	@NullAndEmptySource
	void missingUrlThrowsException(String url) {
		FrankResource resource = createResource(FrankResource.class, url);

		IllegalStateException e = assertThrows(IllegalStateException.class, () -> objectCreator.instantiateResource(resource, null, TestResource.class));
		assertEquals("field [url] is required", e.getMessage());
	}

	@Test
	void unknownClassThrowsClassNotFoundException() {
		FrankResource resource = new FrankResource();
		resource.setType("org.frankframework.does.not.Exist");
		resource.setUrl(URL);

		assertThrows(ClassNotFoundException.class, () -> objectCreator.instantiateResource(resource, null, TestResource.class));
	}

	@Test
	void classOfWrongTypeThrowsException() {
		FrankResource resource = createResource(TestResource.class, URL);

		IllegalStateException e = assertThrows(IllegalStateException.class, () -> objectCreator.instantiateResource(resource, null, DataSource.class));
		assertEquals("class is not of required type [" + TestResource.class.getName() + "]", e.getMessage());
	}

	@Test
	void classWithoutDefaultConstructorThrowsException() {
		FrankResource resource = createResource(NoDefaultConstructorResource.class, URL);

		IllegalStateException e = assertThrows(IllegalStateException.class, () -> objectCreator.instantiateResource(resource, null, NoDefaultConstructorResource.class));
		assertTrue(e.getMessage().startsWith("unable to create resource"));
		assertInstanceOf(NoSuchMethodException.class, e.getCause());
	}

	@Test
	void propertyThatCannotBeConvertedThrowsException() {
		FrankResource resource = createResource(TestResource.class, URL);
		Properties properties = new Properties();
		properties.setProperty("port", "not-a-number");
		resource.setProperties(properties);

		IllegalStateException e = assertThrows(IllegalStateException.class, () -> objectCreator.instantiateResource(resource, null, TestResource.class));
		assertTrue(e.getMessage().startsWith("unable to create resource"));
		assertInstanceOf(IllegalArgumentException.class, e.getCause());
	}

	@Test
	void createsInstanceAndSetsUrl() throws Exception {
		FrankResource resource = createResource(TestResource.class, URL);

		TestResource instance = objectCreator.instantiateResource(resource, null, TestResource.class);

		assertEquals(URL, instance.getUrl());
		assertNull(instance.getHost());
		assertEquals(0, instance.getPort());
		assertFalse(instance.isSecure());
	}

	@Test
	void createsInstanceWhenLookupClassIsSuperType() throws Exception {
		FrankResource resource = createResource(TestResource.class, URL);

		TestInterface instance = objectCreator.instantiateResource(resource, null, TestInterface.class);

		TestResource testResource = assertInstanceOf(TestResource.class, instance);
		assertEquals(URL, testResource.getUrl());
	}

	@Test
	void setsUppercaseUrl() throws Exception {
		FrankResource resource = createResource(UppercaseUrlResource.class, URL);

		UppercaseUrlResource instance = objectCreator.instantiateResource(resource, null, UppercaseUrlResource.class);

		assertEquals(URL, instance.getURL());
	}

	@Test
	void setsBrokerUrl() throws Exception {
		FrankResource resource = createResource(BrokerUrlResource.class, URL);

		BrokerUrlResource instance = objectCreator.instantiateResource(resource, null, BrokerUrlResource.class);

		assertEquals(URL, instance.getBrokerURL());
	}

	// Although URL is a bit of a special case (as it's not a property but a field) it should not be overridden.
	@Test
	void urlPropertyDoesNotOverrideResourceUrl() throws Exception {
		FrankResource resource = createResource(TestResource.class, URL);
		Properties properties = new Properties();
		properties.setProperty("url", "other://url");
		resource.setProperties(properties);
		Properties environment = new Properties();
		environment.setProperty("url", "environment://url");

		TestResource instance = objectCreator.instantiateResource(resource, environment, TestResource.class);

		assertEquals(URL, instance.getUrl());
	}

	@Test
	void setsResourcePropertiesAndConvertsTypes() throws Exception {
		FrankResource resource = createResource(TestResource.class, URL);
		Properties properties = new Properties();
		properties.setProperty("host", "localhost");
		properties.setProperty("port", "8080");
		properties.setProperty("secure", "true");
		properties.setProperty("unknownField", "ignored");
		resource.setProperties(properties);

		TestResource instance = objectCreator.instantiateResource(resource, null, TestResource.class);

		assertEquals("localhost", instance.getHost());
		assertEquals(8080, instance.getPort());
		assertTrue(instance.isSecure());
	}

	@Test
	void setsEnvironmentProperties() throws Exception {
		FrankResource resource = createResource(TestResource.class, URL);
		Properties environment = new Properties();
		environment.setProperty("host", "environment-host");
		environment.setProperty("port", "1234");

		TestResource instance = objectCreator.instantiateResource(resource, environment, TestResource.class);

		assertEquals("environment-host", instance.getHost());
		assertEquals(1234, instance.getPort());
	}

	@Test
	void resourcePropertiesOverrideEnvironmentProperties() throws Exception {
		FrankResource resource = createResource(TestResource.class, URL);
		Properties properties = new Properties();
		properties.setProperty("host", "resource-host");
		resource.setProperties(properties);
		Properties environment = new Properties();
		environment.setProperty("host", "environment-host");
		environment.setProperty("port", "1234");

		TestResource instance = objectCreator.instantiateResource(resource, environment, TestResource.class);

		assertEquals("resource-host", instance.getHost());
		assertEquals(1234, instance.getPort());
	}

	@Test
	void emptyPropertyValuesAreNotSet() throws Exception {
		FrankResource resource = createResource(TestResource.class, URL);
		Properties environment = new Properties();
		environment.setProperty("host", "");

		TestResource instance = objectCreator.instantiateResource(resource, environment, TestResource.class);

		assertFalse(instance.isHostSetterCalled());
		assertNull(instance.getHost());
	}

	@Test
	void credentialsOverrideUserAndPasswordProperties() throws Exception {
		FrankResource resource = createResource(TestResource.class, URL);
		resource.setUsername("myUser");
		resource.setPassword("myPassword");
		Properties properties = new Properties();
		properties.setProperty("user", "propertyUser");
		properties.setProperty("password", "propertyPassword");
		resource.setProperties(properties);

		TestResource instance = objectCreator.instantiateResource(resource, null, TestResource.class);

		assertEquals("myUser", instance.getUser());
		assertEquals("myPassword", instance.getPassword());
	}

	@Test
	void userAndPasswordPropertiesUsedWithoutCredentials() throws Exception {
		FrankResource resource = createResource(TestResource.class, URL);
		Properties properties = new Properties();
		properties.setProperty("user", "propertyUser");
		properties.setProperty("password", "propertyPassword");
		resource.setProperties(properties);

		TestResource instance = objectCreator.instantiateResource(resource, null, TestResource.class);

		assertEquals("propertyUser", instance.getUser());
		assertEquals("propertyPassword", instance.getPassword());
	}

	// ---- JDBC Driver to DataSource ----

	@Test
	void driverIsWrappedInDataSource() throws Exception {
		FrankResource resource = createResource(org.h2.Driver.class, H2_URL);
		resource.setUsername("sa");
		resource.setPassword("secret");
		Properties properties = new Properties();
		properties.setProperty("DB_CLOSE_DELAY", "-1");
		resource.setProperties(properties);

		DataSource dataSource = objectCreator.instantiateResource(resource, null, DataSource.class);

		DriverManagerDataSource dmds = assertInstanceOf(DriverManagerDataSource.class, dataSource);
		assertEquals(H2_URL, dmds.getUrl());
		assertEquals("sa", dmds.getUsername());
		assertEquals("secret", dmds.getPassword());

		Properties connectionProperties = dmds.getConnectionProperties();
		assertNotNull(connectionProperties);
		assertEquals("-1", connectionProperties.getProperty("DB_CLOSE_DELAY"));
		assertEquals("sa", connectionProperties.getProperty("user"));
		assertEquals("secret", connectionProperties.getProperty("password"));
	}

	@Test
	void driverIsCreatedDirectlyWhenLookupClassIsDriver() throws Exception {
		FrankResource resource = createResource(org.h2.Driver.class, H2_URL);

		Driver driver = objectCreator.instantiateResource(resource, null, Driver.class);

		assertInstanceOf(org.h2.Driver.class, driver);
	}

	@Test
	void getInterfaces() {
		assertEquals("[" + TestInterface.class.getName() + "]", ObjectCreator.getInterfaces(TestResource.class));
	}

	@Test
	void getInterfacesWithoutInterfaces() {
		assertEquals("[]", ObjectCreator.getInterfaces(BrokerUrlResource.class));
	}

	// ---- Helpers ----

	private static FrankResource createResource(Class<?> type, String url) {
		FrankResource resource = new FrankResource();
		resource.setName("test-resource");
		resource.setType(type.getName());
		resource.setUrl(url);
		return resource;
	}

	public interface TestInterface {
	}

	public static class TestResource implements TestInterface {
		private String url;
		private String host;
		private @Getter @Setter int port;
		private @Getter @Setter boolean secure;
		private String user;
		private String password;
		private boolean hostSetterCalled = false;

		public String getUrl() {
			return url;
		}

		public void setUrl(String url) {
			this.url = url;
		}

		public String getHost() {
			return host;
		}

		public void setHost(String host) {
			this.hostSetterCalled = true;
			this.host = host;
		}

		public boolean isHostSetterCalled() {
			return hostSetterCalled;
		}

		public String getUser() {
			return user;
		}

		public void setUser(String user) {
			this.user = user;
		}

		public String getPassword() {
			return password;
		}

		public void setPassword(String password) {
			this.password = password;
		}
	}

	public static class UppercaseUrlResource {
		private String url;

		public String getURL() {
			return url;
		}

		public void setURL(String url) {
			this.url = url;
		}
	}

	public static class BrokerUrlResource {
		private String brokerURL;

		public String getBrokerURL() {
			return brokerURL;
		}

		public void setBrokerURL(String brokerURL) {
			this.brokerURL = brokerURL;
		}
	}

	public static class NoDefaultConstructorResource {
		public NoDefaultConstructorResource(String ignored) {
			// No default constructor
		}
	}
}
