package org.frankframework.util;

import static org.hamcrest.CoreMatchers.everyItem;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.in;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class PropertyLoaderTest {

	private final ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
	private final String propertyFile = "StringResolver.properties";
	private PropertyLoader constants;

	@BeforeEach
	public void setUp() {
		constants = new PropertyLoader(classLoader, propertyFile);
	}

	@Test
	public void getProperty() {
		assertEquals("value1", constants.getProperty("key1"));
	}

	@Test
	public void resolveProperty() {
		assertEquals("value1", constants.get("key2"));
		assertEquals("value1", constants.getProperty("key2"));
	}

	@Test
	public void testMultiCycles() {
		assertEquals("value1.value2.value1", constants.get("key4"));
		assertEquals("value1.value2.value1", constants.getProperty("key4"));
	}

	@Test
	public void testMultiCyclesWithSystemOverrides() {
		try {
			System.setProperty("key3", "overridden");

			assertEquals("value1.overridden", constants.getProperty("key4"));
		} finally {
			System.clearProperty("key3");
		}
	}

	@Test
	public void testSystemPropertyThatReferencesAppConstant() {
		try {
			System.setProperty("ref_to_key4", "444_${key4}");
			System.setProperty("key3", "overridden");

			assertEquals("444_value1.overridden", constants.getProperty("ref_to_key4"));
		} finally {
			System.clearProperty("ref_to_key4");
			System.clearProperty("key3");
		}
	}

	@Test
	public void testContainsKeyInApplicationProperties() {
		assertTrue(constants.containsKey("key4"));
	}

	@Test
	public void testContainsKeyInSystemProperties() {
		try {
			assertFalse(constants.containsKey("dummy.property"));
			System.setProperty("dummy.property", "value");

			assertTrue(constants.containsKey("dummy.property"));
		} finally {
			System.clearProperty("dummy.property");
		}
	}

	@Test
	public void testContainsKeyInEnvironmentProperties() {
		assertTrue(constants.containsKey("java.version"));
	}

	@Test
	public void getBoolean() {
		assertTrue(constants.getBoolean("boolean", false));
		assertFalse(constants.getBoolean("non.existing.boolean", false));
	}

	@Test
	public void getInt() {
		assertEquals(1, constants.getInt("int", 0));
		assertEquals(0, constants.getInt("non.existing.int", 0));
	}

	@Test
	public void getLong() {
		assertEquals(2L, constants.getLong("long", 0L));
		assertEquals(0L, constants.getLong("non.existing.long", 0L));
	}

	@Test
	public void getDouble() {
		assertEquals(3.0, constants.getDouble("double", 0.0));
		assertEquals(0.0, constants.getDouble("non.existing.double", 0.0));
	}

	@Test
	public void getListProperty() {
		List<String> list = constants.getListProperty("testMultiResolve");
		assertEquals(5, list.size());
		assertTrue(list.contains("one"));
		assertTrue(list.contains("two"));
	}

	@Test
	public void getEmptyListProperty() {
		List<String> list = constants.getListProperty("empty.list.property");
		assertNotNull(list);
		assertEquals(0, list.size());
	}

	@Test
	public void testMultiResolve() {
		assertEquals("one,two,three_value1value1,my_value2.value1,StageSpecifics_value1.value2.value1", constants.getProperty("testMultiResolve"));
	}

	@Test
	public void callUnresolvedProperty() {
		assertEquals("${key1}", constants.getUnresolvedProperty("key2"));
	}

	@Test
	public void callNonExistingProperty() {
		assertNull(constants.getProperty("i.dont.exist"));
		assertEquals("default", constants.getString("i.dont.exist", "default"));
		assertEquals("default", constants.getProperty("i.dont.exist", "default"));
	}

	@Test
	public void setAndGetStringProperty() {
		constants.setProperty("property.type.string", "string");
		assertEquals("string", constants.getString("property.type.string", ""));
	}

	@Test
	public void setAndGetBooleanProperty() {
		constants.setProperty("property.type.boolean", "true");
		assertTrue(constants.getBoolean("property.type.boolean", false));
	}

	@Test
	public void setAndGetIntProperty() {
		constants.setProperty("property.type.int", "123");
		assertEquals(123, constants.getInt("property.type.int", 0));
	}

	@Test
	public void setAndGetLongProperty() {
		constants.setProperty("property.type.long", "123");
		assertEquals(123, constants.getLong("property.type.long", 0));
	}

	@Test
	public void setAndGetDoubleProperty() {
		constants.setProperty("property.type.double", "123.456");
		assertEquals(123.456, constants.getDouble("property.type.double", 0.0), 0);
	}

	@Test
	public void testUtf8EncodedPropertyFile() {
		assertEquals("‘’", constants.getProperty("encoding.utf8"));
	}

	@Test
	public void testYAML() {
		PropertyLoader properties = new PropertyLoader("ParserTestFiles/Types.yaml");

		assertAll(
				() -> assertEquals("value", properties.get("single")),
				() -> assertEquals("this is a nice value", properties.get("sentence")),
				() -> assertEquals("test1,test2,123", properties.get("list")),

				() -> assertEquals("1", properties.get("list.map.one")),
				() -> assertEquals("2", properties.get("list.map.two")),

				() -> assertEquals("1", properties.get("map.one")),
				() -> assertEquals("2", properties.get("map.two")),
				() -> assertEquals("3", properties.get("map.three")),

				() -> assertEquals("100", properties.get("array.Sergi.value")),
				() -> assertEquals("50", properties.get("array.Niels.value")),

				() -> assertEquals("1", properties.get("recursive.map.one")),
				() -> assertEquals("2", properties.get("recursive.map.two")),
				() -> assertEquals("3", properties.get("recursive.map.three")),

				() -> assertEquals("drie", properties.get("map.with.property")),
				() -> assertEquals("", properties.get("empty"))
		);
	}

	@Test
	public void wrongExtensionThrowError() {
		IllegalArgumentException eae = assertThrows(IllegalArgumentException.class, () -> new PropertyLoader("ParserTestFiles/Properties.extensionNonSupported"));
		assertEquals("Extension not supported: extensionNonSupported", eae.getMessage());
	}

	@Test
	public void testMultiFilesOverwritingProperties() {
		PropertyLoader yamlConstants = new PropertyLoader("ParserTestFiles/ResolveTest1.yaml");
		yamlConstants.load(PropertyLoaderTest.class.getClassLoader(), "ParserTestFiles/ResolveTest2.properties");
		yamlConstants.load(PropertyLoaderTest.class.getClassLoader(), "ParserTestFiles/ResolveTest3.yaml");

		assertEquals("Piet", yamlConstants.getProperty("Resolve1"));
		assertEquals("Pat", yamlConstants.getProperty("InverseResolve3"));
	}

	@Test
	public void testYamlFromPropertiesConverter() {
		PropertyLoader yamlConstants = new PropertyLoader("ParserTestFiles/YamlProperties.yaml");

		String p2y = PropertiesParser.parseFile(property2Reader(yamlConstants));

		YamlParser parser = new YamlParser();
		Properties yamlProperties = parser.load(new StringReader(p2y));

		assertThat(yamlConstants.entrySet(), everyItem(is(in(yamlProperties.entrySet()))));
		assertThat(yamlProperties.entrySet(), everyItem(is(in(yamlConstants.entrySet()))));
	}

	private StringReader property2Reader(PropertyLoader constants) {
		// convert the AppConstants to string, so that it can be read as a file
		StringBuilder stringBuilder = new StringBuilder();
		for (Object key : constants.keySet()) {
			stringBuilder.append(key).append("=").append(constants.getUnresolvedProperty((String) key)).append("\n");
		}
		return new StringReader(stringBuilder.toString());
	}

	@Test
	public void stringPropertyNamesListsEverythingThatCanBeResolved() {
		System.setProperty("propertyloader.test.fromSystemProperty", "value");
		try {
			Set<String> names = constants.stringPropertyNames();

			// A property the instance holds itself, a system property, and the environment variables
			assertTrue(names.contains("key1"));
			assertTrue(names.contains("propertyloader.test.fromSystemProperty"));
			assertTrue(names.containsAll(System.getenv().keySet()));
			// Every listed name can indeed be resolved
			assertEquals("value", constants.getProperty("propertyloader.test.fromSystemProperty"));
			assertTrue(constants.containsKey("propertyloader.test.fromSystemProperty"));
		} finally {
			System.clearProperty("propertyloader.test.fromSystemProperty");
		}
	}

	@Test
	public void ownStringPropertyNamesLeavesOutTheOtherSources() {
		System.setProperty("propertyloader.test.fromSystemProperty", "value");
		try {
			Set<String> names = constants.ownStringPropertyNames();

			assertTrue(names.contains("key1"));
			assertFalse(names.contains("propertyloader.test.fromSystemProperty"));
		} finally {
			System.clearProperty("propertyloader.test.fromSystemProperty");
		}
	}

	@Test
	public void theContentsOfTheMapItselfAreUnchanged() {
		System.setProperty("propertyloader.test.fromSystemProperty", "value");
		try {
			assertFalse(constants.keySet().contains("propertyloader.test.fromSystemProperty"));
			assertFalse(constants.entrySet().stream().anyMatch(entry -> "propertyloader.test.fromSystemProperty".equals(entry.getKey())));
		} finally {
			System.clearProperty("propertyloader.test.fromSystemProperty");
		}
	}
}
