/*
   Copyright 2022-2024 WeAreFrank!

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
package org.frankframework.lifecycle.servlets;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.http.HttpServletResponse;

import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

import lombok.Setter;

import org.frankframework.credentialprovider.CredentialFactory;
import org.frankframework.credentialprovider.ICredentials;

/**
 * Authenticator for in-memory authentication.
 * <p>
 * This authenticator provides a simple way to authenticate using a single username and password stored in memory.
 * </p>
 * <p>
 * This authenticator should be configured by setting its type to 'IN_MEMORY', for example:
 * <pre>{@code
 * application.security.console.authentication.type=IN_MEMORY
 * application.security.console.authentication.username=admin
 * application.security.console.authentication.password=secret
 * }</pre>
 * </p>
 * <p>
 * With {@code apiKeyHeader} set, callers send a single key in that request header instead of a Basic login. The key is the
 * password. The username is optional then: the authenticated caller is named after the alias's username, else the configured
 * {@code username}, else {@value #DEFAULT_API_KEY_USERNAME}. This lets a secret that holds only a key be used as is.
 * </p>
 */
public class InMemoryAuthenticator extends AbstractServletAuthenticator {
	private static final String NOOP_PREFIX = "{noop}";

	/**
	 * Compares a presented API key with the configured one in constant time (bytes, MessageDigest.isEqual), so the
	 * time a refusal takes does not reveal how much of the key was right. Only used for the header key.
	 */
	static final PasswordEncoder CONSTANT_TIME_KEY_MATCHER = new PasswordEncoder() {
		@Override
		public String encode(CharSequence rawPassword) {
			return NOOP_PREFIX + rawPassword;
		}

		@Override
		public boolean matches(CharSequence rawPassword, String encodedPassword) {
			if (rawPassword == null || encodedPassword == null) {
				return false;
			}
			String expected = encodedPassword.startsWith(NOOP_PREFIX) ? encodedPassword.substring(NOOP_PREFIX.length()) : encodedPassword;
			return MessageDigest.isEqual(rawPassword.toString().getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
		}
	};

	/** The caller's name when an API key is used and neither the alias nor the configuration supplies a username. */
	public static final String DEFAULT_API_KEY_USERNAME = "api-key";

	/**
	 * The username to use for authentication.
	 */
	private @Setter String username = null;

	/**
	 * The password to use for authentication.
	 */
	private @Setter String password = null;

	/**
	 * AuthAlias to retrieve the username and password from.
	 * Is an alternative to setting the username and password directly.
	 */
	private @Setter String authAlias = null;

	/**
	 * Authenticate a single opaque key in this request header instead of a Basic login. The key is compared with the
	 * password; a username is not required.
	 */
	private @Setter @Nullable String apiKeyHeader;

	@Override
	public SecurityFilterChain configure(HttpSecurity http) {
		ICredentials credentials = CredentialFactory.getCredentials(authAlias, username, password);
		UserDetails userDetails = createUserDetails(credentials);

		InMemoryUserDetailsManager udm = new InMemoryUserDetailsManager(userDetails);
		String headerName = apiKeyHeader;
		if (headerName != null) {
			if (!headerName.matches("[A-Za-z0-9-]+")) {
				throw new IllegalArgumentException("Invalid API key header name");
			}
			AuthenticationEntryPoint unauthorized = (request, response, error) -> response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
			DaoAuthenticationProvider provider = new DaoAuthenticationProvider(udm);
			provider.setPasswordEncoder(CONSTANT_TIME_KEY_MATCHER);
			var filter = new BasicAuthenticationFilter(new ProviderManager(provider), unauthorized);
			filter.setAuthenticationConverter(request -> {
				var values = request.getHeaders(headerName);
				if (!values.hasMoreElements()) {
					return null;
				}
				String key = values.nextElement();
				if (values.hasMoreElements() || StringUtils.isBlank(key)) {
					throw new BadCredentialsException("Expected one API key");
				}
				return UsernamePasswordAuthenticationToken.unauthenticated(userDetails.getUsername(), key);
			});
			http.addFilter(filter).exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized));
			return http.build();
		}
		http.userDetailsService(udm);

		http.httpBasic(basic -> basic.realmName("Frank")); // Uses a BasicAuthenticationEntryPoint to force users to log in

		return http.build();
	}

	protected UserDetails createUserDetails(ICredentials credentials) {
		String user = credentials.getUsername();
		String pass = credentials.getPassword();

		if (apiKeyHeader != null) {
			if (StringUtils.isBlank(pass)) {
				throw new IllegalArgumentException("An API key must be provided either directly as the password or via an AuthAlias");
			}
			if (StringUtils.isBlank(user)) {
				user = StringUtils.isNotBlank(username) ? username : DEFAULT_API_KEY_USERNAME;
			}
		}

		if (StringUtils.isBlank(user) || StringUtils.isBlank(pass)) {
			throw new IllegalArgumentException("Username and Password must be provided either directly or via an AuthAlias");
		}

		return User.builder()
				.username(user)
				.password("{noop}"+pass)
				.roles(getSecurityRoles().toArray(new String[0]))
				.build();
	}
}
