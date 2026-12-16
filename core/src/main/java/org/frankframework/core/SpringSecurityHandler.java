/*
   Copyright 2025-2026 WeAreFrank!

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
package org.frankframework.core;

import java.io.Serializable;
import java.security.Principal;

import org.apache.commons.lang3.NotImplementedException;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import lombok.extern.log4j.Log4j2;

/**
 * ISecurityHandler implementation that uses Spring Security's SecurityContextHolder to retrieve the user information. Since the application is fully
 * based on spring and spring security, the SecurityContextHolder should always be filled for urls where security is enabled.
 *
 * @author evandongen
 */
@NullMarked
@Log4j2
public class SpringSecurityHandler implements ISecurityHandler, Serializable {
	private final @Nullable Authentication authentication;

	public SpringSecurityHandler() {
		this.authentication = SecurityContextHolder.getContext().getAuthentication();
	}

	@Override
	public boolean isUserInRole(String role) throws NotImplementedException {
		if (authentication == null) {
			log.info("no authentication object found");
			return false;
		}
		log.trace("authentication object found [{}]", () -> authentication);

		log.info("validating if user [{}] contains role [{}]", authentication::getPrincipal, () -> role);
		return authentication.getAuthorities().stream()
				.map(GrantedAuthority::getAuthority)
				.filter(authority -> authority != null && authority.startsWith("ROLE_"))
				.map(authority -> authority.substring(5))
				.anyMatch(authority -> authority.equalsIgnoreCase(role));
	}

	@Override
	public @Nullable Principal getPrincipal() throws NotImplementedException {
		return authentication;
	}
}
