package org.frankframework.management.bus.endpoints;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;
import jakarta.json.JsonString;

import org.apache.commons.io.FilenameUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.frankframework.lifecycle.ShowLogDirectory;
import org.frankframework.management.bus.BusAction;
import org.frankframework.management.bus.BusException;
import org.frankframework.management.bus.BusMessageUtils;
import org.frankframework.management.bus.BusTestBase;
import org.frankframework.management.bus.BusTopic;
import org.frankframework.testutil.MatchUtils;
import org.frankframework.testutil.SpringRootInitializer;
import org.frankframework.testutil.TestFileUtils;
import org.frankframework.util.JsonDirectoryInfoTest;

@SpringJUnitConfig(initializers = {SpringRootInitializer.class})
public class TestShowLogDirectory extends BusTestBase {

	private static final String REQUIRED_ROLE = "IbisAdmin";

	private Path logDirectory;

	@Override
	@BeforeEach
	public void setUp() throws Exception {
		URL base = JsonDirectoryInfoTest.class.getResource("/ClassLoader/DirectoryClassLoaderRoot");
		assertNotNull(base, "cannot find root directory");
		logDirectory = Paths.get(base.toURI());
	}

	@Test
	@WithMockUser(roles = { "IbisTester" })
	public void getLogDirectory() throws Exception {
		String json = new ShowLogDirectory().getLogDirectory(createLogDirectoryRequest()).getPayload();

		String showLogDirectory = TestFileUtils.getTestFile("/Management/showLogDirectory.json");
		MatchUtils.assertJsonEquals(showLogDirectory, applyIgnores(logDirectory.toString(), json));
	}

	@Test
	@WithMockUser(roles = { "IbisTester" })
	public void directoryNotAllowedWithoutRole() {
		ShowLogDirectory showLogDir = restrictPath(logDirectory);
		Message<String> request = createLogDirectoryRequest();

		BusException e = assertThrows(BusException.class, () -> showLogDir.getLogDirectory(request));
		assertEquals(403, e.getStatusCode());
		assertEquals("Access to path (" + logDirectory + ") not allowed!", e.getMessage());
	}

	@Test
	@WithMockUser(roles = { "IbisTester", REQUIRED_ROLE })
	public void directoryAllowedWithRole() {
		List<String> names = getListedNames(restrictPath(logDirectory));

		assertTrue(names.contains("ClassLoader"), "expected directory contents to be listed: " + names);
	}

	@Test
	@WithMockUser(roles = { "IbisTester" })
	public void subDirectoryHiddenWithoutRole() {
		List<String> names = getListedNames(restrictPath(logDirectory.resolve("Config")));

		assertFalse(names.contains("Config"), "restricted directory should not be listed: " + names);
		assertTrue(names.contains("ClassLoader"), "unrestricted directory should be listed: " + names);
	}

	@Test
	@WithMockUser(roles = { "IbisTester", REQUIRED_ROLE })
	public void subDirectoryShownWithRole() {
		List<String> names = getListedNames(restrictPath(logDirectory.resolve("Config")));

		assertTrue(names.contains("Config"), "restricted directory should be listed for a user with the role: " + names);
	}

	@Test
	@WithMockUser(roles = { "IbisTester" })
	public void fileHiddenWithoutRole() {
		List<String> names = getListedNames(restrictPath(logDirectory.resolve("Configuration.xml")));

		assertFalse(names.contains("Configuration.xml"), "restricted file should not be listed: " + names);
		assertTrue(names.contains("Configuration.jar"), "unrestricted file should be listed: " + names);
	}

	@Test
	@WithMockUser(roles = { "IbisTester", REQUIRED_ROLE })
	public void fileShownWithRole() {
		List<String> names = getListedNames(restrictPath(logDirectory.resolve("Configuration.xml")));

		assertTrue(names.contains("Configuration.xml"), "restricted file should be listed for a user with the role: " + names);
	}

	@Test
	@WithMockUser(roles = { "IbisTester" })
	public void parentDirectoryHiddenWithoutRole() {
		List<String> names = getListedNames(restrictPath(logDirectory.getParent()));

		assertFalse(names.contains(".."), "restricted parent directory should not be listed: " + names);
		assertTrue(names.contains("ClassLoader"), "directory contents should still be listed: " + names);
	}

	@Test
	@WithMockUser(roles = { "IbisTester", REQUIRED_ROLE })
	public void parentDirectoryShownWithRole() {
		List<String> names = getListedNames(restrictPath(logDirectory.getParent()));

		assertTrue(names.contains(".."), "restricted parent directory should be listed for a user with the role: " + names);
	}

	/**
	 * Creates a {@link ShowLogDirectory} where every path is readable, except for the given path,
	 * which may only be read by users with the {@value #REQUIRED_ROLE} role.
	 * Still uses BusMessageUtils.hasAnyRole() to check for the role, so we can test the actual
	 * role binding with {@link WithMockUser}.
	 */
	private static ShowLogDirectory restrictPath(Path restrictedPath) {
		Path restricted = restrictedPath.toAbsolutePath().normalize();
		return new ShowLogDirectory() {
			@Override
			protected boolean readAllowed(String path) {
				return !restricted.equals(Path.of(path).toAbsolutePath().normalize()) || BusMessageUtils.hasAnyRole(REQUIRED_ROLE);
			}
		};
	}

	private Message<String> createLogDirectoryRequest() {
		MessageBuilder<String> request = createRequestMessage("NONE", BusTopic.LOGGING, BusAction.GET);
		request.setHeader("directory", logDirectory.toString());
		return request.build();
	}

	private List<String> getListedNames(ShowLogDirectory showLogDir) {
		String json = showLogDir.getLogDirectory(createLogDirectoryRequest()).getPayload();
		try (JsonReader reader = Json.createReader(new StringReader(json))) {
			JsonObject root = reader.readObject();
			return root.getJsonArray("list").getValuesAs(JsonObject.class).stream()
					.map(entry -> entry.getJsonString("name"))
					.map(JsonString::getString)
					.toList();
		}
	}

	private String applyIgnores(String base, String message) {
		String normalizedPath = FilenameUtils.normalize(base, true);
		int i = normalizedPath.indexOf("/core/target/");
		String workDir = normalizedPath.substring(0, i);
		return message.replaceAll(workDir, "IGNORE").replaceAll("\\d{8,}", "\"IGNORE\"");
	}
}
