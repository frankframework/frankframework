package org.frankframework.lifecycle.servlets;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.userdetails.UserDetails;

import org.frankframework.credentialprovider.CredentialFactory;
import org.frankframework.credentialprovider.ICredentials;

public class InMemoryAuthenticatorTest extends ServletAuthenticatorTest<InMemoryAuthenticator> {

	@Override
	protected InMemoryAuthenticator createAuthenticator() {
		return spy(new InMemoryAuthenticator());
	}

	@Test
	public void noPassword() {
		authenticator.setUsername("but-no password");

		// Arrange
		ServletConfiguration config = createServletConfiguration();
		config.setUrlMapping("/dummy");
		config.setSecurityRoles(new String[] {"IbisTester"});
		authenticator.registerServlet(config);

		IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> authenticator.configureHttpSecurity(httpSecurity));
		assertEquals("Username and Password must be provided either directly or via an AuthAlias", ex.getMessage());
	}

	@Test
	public void defaultSetup() {
		authenticator.setUsername("tra");
		authenticator.setPassword("lala");

		// Arrange
		ServletConfiguration config = createServletConfiguration();
		config.setUrlMapping("/dummy");
		config.setSecurityRoles(new String[] {"IbisTester"});
		authenticator.registerServlet(config);

		ArgumentCaptor<ICredentials> credentialCapture = ArgumentCaptor.captor();

		// Act
		assertDoesNotThrow(() -> authenticator.configureHttpSecurity(httpSecurity));
		verify(authenticator).createUserDetails(credentialCapture.capture());
		assertEquals("tra", credentialCapture.getValue().getUsername());
		assertEquals("lala", credentialCapture.getValue().getPassword());
	}

	@Test
	public void testAuthAlias() {
		authenticator.setUsername("tra");
		authenticator.setAuthAlias("alias1");

		// Arrange
		ServletConfiguration config = createServletConfiguration();
		config.setUrlMapping("/dummy");
		config.setSecurityRoles(new String[] {"IbisTester"});
		authenticator.registerServlet(config);

		ArgumentCaptor<ICredentials> credentialCapture = ArgumentCaptor.captor();

		// Act
		assertDoesNotThrow(() -> authenticator.configureHttpSecurity(httpSecurity));
		verify(authenticator).createUserDetails(credentialCapture.capture());
		assertEquals("username1", credentialCapture.getValue().getUsername());
		assertEquals("password1", credentialCapture.getValue().getPassword());
	}

	@Test
	public void apiKeyFromAliasWithoutUsernameUsesConfiguredUsername() {
		authenticator.setUsername("partner");
		authenticator.setAuthAlias("keyonly");
		authenticator.setApiKeyHeader("X-Api-Key");
		registerDummyServlet();

		assertDoesNotThrow(() -> authenticator.configureHttpSecurity(httpSecurity));
		UserDetails user = authenticator.createUserDetails(CredentialFactory.getCredentials("keyonly", null, null));
		assertEquals("partner", user.getUsername());
		assertEquals("{noop}key1", user.getPassword());
	}

	@Test
	public void apiKeyWithoutAnyUsernameUsesDefaultName() {
		authenticator.setAuthAlias("keyonly");
		authenticator.setApiKeyHeader("X-Api-Key");
		registerDummyServlet();

		assertDoesNotThrow(() -> authenticator.configureHttpSecurity(httpSecurity));
		UserDetails user = authenticator.createUserDetails(CredentialFactory.getCredentials("keyonly", null, null));
		assertEquals(InMemoryAuthenticator.DEFAULT_API_KEY_USERNAME, user.getUsername());
	}

	@Test
	public void apiKeyFromAliasWithUsernameKeepsIt() {
		authenticator.setUsername("partner");
		authenticator.setAuthAlias("alias1");
		authenticator.setApiKeyHeader("X-Api-Key");
		registerDummyServlet();

		assertDoesNotThrow(() -> authenticator.configureHttpSecurity(httpSecurity));
		UserDetails user = authenticator.createUserDetails(CredentialFactory.getCredentials("alias1", null, null));
		assertEquals("username1", user.getUsername());
	}

	@Test
	public void apiKeyWithoutKeyIsRefused() {
		authenticator.setUsername("partner");
		authenticator.setApiKeyHeader("X-Api-Key");
		registerDummyServlet();

		IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> authenticator.configureHttpSecurity(httpSecurity));
		assertEquals("An API key must be provided either directly as the password or via an AuthAlias", ex.getMessage());
	}

	@Test
	public void basicLoginStillNeedsUsername() {
		authenticator.setAuthAlias("keyonly");
		registerDummyServlet();

		IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> authenticator.configureHttpSecurity(httpSecurity));
		assertEquals("Username and Password must be provided either directly or via an AuthAlias", ex.getMessage());
	}

	private void registerDummyServlet() {
		ServletConfiguration config = createServletConfiguration();
		config.setUrlMapping("/dummy");
		config.setSecurityRoles(new String[] {"IbisTester"});
		authenticator.registerServlet(config);
	}

	@Test
	public void apiKeyIsComparedAsBytes() {
		var matcher = InMemoryAuthenticator.CONSTANT_TIME_KEY_MATCHER;
		assertTrue(matcher.matches("key1", "{noop}key1"));
		assertFalse(matcher.matches("key2", "{noop}key1"));
		assertFalse(matcher.matches("key", "{noop}key1"));
		assertFalse(matcher.matches("key1-longer", "{noop}key1"));
		assertFalse(matcher.matches(null, "{noop}key1"));
		assertTrue(matcher.matches("sleutel-é", matcher.encode("sleutel-é")));
	}
}
